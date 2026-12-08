package com.personal10k.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal10k.app.data.local.AccountCacheEntity
import com.personal10k.app.data.remote.MobileSnapshotDto
import com.personal10k.app.data.remote.MobileStatementRowDto
import com.personal10k.app.ui.components.StringDiagramCard
import com.personal10k.app.ui.theme.AppleCard
import com.personal10k.app.ui.theme.AppleSegmentedBar
import com.personal10k.app.ui.theme.CategoryVisuals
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
    var selectedNode by remember { mutableStateOf<String?>(null) } // null = overview, else IS/CI/NW/CF/BS
    var fullSheetNode by remember { mutableStateOf<String?>(null) }
    var overviewTab by remember { mutableStateOf("ASSETS") } // ASSETS | LIAB

    fun t(std: String, plain: String) = if (plainTerm) plain else std

    fun statementMeta(node: String, snap: MobileSnapshotDto): Triple<String, String, List<MobileStatementRowDto>> =
        when (node) {
            "IS" -> Triple(t("合并利润表", "收支损益表"), "${snap.diagram.periodLabel} · Statements of Operations", snap.statements.IS)
            "CI" -> Triple(t("合并综合收益表", "含浮盈总盈亏表"), "${snap.diagram.periodLabel} · Comprehensive Income", snap.statements.CI)
            "BS" -> Triple(t("合并资产负债表", "资产与欠款快照"), "截至 ${snap.asOfDate} · Balance Sheet", snap.statements.BS)
            "NW" -> Triple(t("合并股东权益变动表", "净资产变动表"), "${snap.diagram.periodLabel} · Shareholders' Equity", snap.statements.NW)
            else -> Triple(t("合并现金流量表", "现金进出流水表"), "${snap.diagram.periodLabel} · Cash Flows", snap.statements.CF)
        }

    // Full-Height iOS Modal Bottom Sheet for deep-reading any Form 10-K Statement
    if (fullSheetNode != null && snapshot != null) {
        val (title, sub, rows) = statementMeta(fullSheetNode!!, snapshot)
        ModalBottomSheet(
            onDismissRequest = { fullSheetNode = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = palette.canvas
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 28.dp)
            ) {
                StatementTableCard(
                    title = title,
                    subtitle = sub,
                    rows = rows,
                    plainTerm = plainTerm,
                    masked = masked,
                    onExpand = null
                )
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
        if (snapshot == null) {
            Column(
                modifier = Modifier.fillMaxSize().padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("暂无本地财报缓存", style = MaterialTheme.typography.titleMedium, color = palette.ink)
                Spacer(Modifier.height(8.dp))
                Text(
                    "下拉刷新即可同步 5 节点 String Diagram 与完整 Form 10-K 报表。",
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
        val assetAccounts = remember(accounts) {
            accounts.filter { it.root == "Assets" && abs(it.balance) >= 0.01 }
                .sortedByDescending { abs(it.balance) }
        }
        val liabAccounts = remember(accounts) {
            accounts.filter { it.root == "Liabilities" && abs(it.balance) >= 0.01 }
                .sortedByDescending { abs(it.balance) }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Airy Apple Editorial Net Worth Header (directly on grouped canvas — zero redundant boxing!)
            item(key = "editorial_hero") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = t("股东权益 · 净资产", "当前净身家"),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = palette.ink2
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(if (snapshot.valid && snapshot.maxDiff == 0.0) palette.positive else palette.warn)
                            )
                            Text(
                                text = "${snapshot.asOfDate.takeLast(5)} · ${if (snapshot.valid && snapshot.maxDiff == 0.0) "试算平衡" else "待核对"}",
                                style = TextStyle(fontSize = 11.5.sp, fontFeatureSettings = "tnum"),
                                color = palette.ink3
                            )
                        }
                    }

                    Spacer(Modifier.height(2.dp))

                    Text(
                        text = MoneyFmt.amount(k.totalEquity, masked),
                        style = TextStyle(
                            fontSize = 38.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-1.2).sp,
                            fontFeatureSettings = "tnum"
                        ),
                        color = palette.ink,
                        maxLines = 1
                    )

                    Spacer(Modifier.height(10.dp))

                    // Clean 3-column hairline summary strip
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        EditorialStat(
                            label = t("总资产", "总家底"),
                            value = MoneyFmt.wan(k.totalAssets, masked),
                            valueColor = palette.ink,
                            modifier = Modifier.weight(1f)
                        )
                        VerticalHairline(palette.border)
                        EditorialStat(
                            label = t("总负债", "总欠款"),
                            value = MoneyFmt.wan(k.totalLiab, masked),
                            valueColor = palette.negative,
                            modifier = Modifier.weight(1f).padding(start = 12.dp)
                        )
                        VerticalHairline(palette.border)
                        EditorialStat(
                            label = t("负债率", "欠款比"),
                            value = MoneyFmt.pct(k.debtRatio),
                            valueColor = palette.ink2,
                            modifier = Modifier.weight(1f).padding(start = 12.dp)
                        )
                    }
                }
            }

            // 2. Iconic Compact 3-Column String Diagram (Above the fold!)
            item(key = "string_diagram") {
                StringDiagramCard(
                    diagram = snapshot.diagram,
                    selectedNode = selectedNode,
                    plainTerm = plainTerm,
                    masked = masked,
                    onSelectNode = { selectedNode = it },
                    onOpenFullStatement = { fullSheetNode = it }
                )
            }

            // 3. Instant Context Section Directly Below String Diagram
            item(key = "context_panel") {
                AnimatedContent(
                    targetState = selectedNode,
                    transitionSpec = {
                        (fadeIn() + slideInVertically { it / 16 }) togetherWith fadeOut()
                    },
                    label = "briefContext"
                ) { node ->
                    if (node != null) {
                        val (title, sub, rows) = statementMeta(node, snapshot)
                        StatementTableCard(
                            title = title,
                            subtitle = sub,
                            rows = rows,
                            plainTerm = plainTerm,
                            masked = masked,
                            onExpand = { fullSheetNode = node }
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            // 2-Column Apple Health Bento
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                BentoMetricTile(
                                    modifier = Modifier.weight(1f),
                                    title = t("本月净结余", "本月攒下"),
                                    value = MoneyFmt.amount(k.mtdNetIncome, masked, signed = true),
                                    valueColor = if (k.mtdNetIncome >= 0) palette.positive else palette.negative,
                                    caption = "收 ${MoneyFmt.wanShort(k.mtdIncome, masked)} · 支 ${MoneyFmt.wanShort(k.mtdExpense, masked)}"
                                )
                                BentoMetricTile(
                                    modifier = Modifier.weight(1f),
                                    title = t("流动净金融资产", "可动用净钱"),
                                    value = MoneyFmt.amount(k.liquidNetFinancial, masked),
                                    valueColor = palette.accent,
                                    caption = "现金 ${MoneyFmt.wan(k.cashTotal, masked)} · 流动比 ${k.currentRatio?.let { String.format(Locale.US, "%.1fx", it) } ?: "—"}"
                                )
                            }

                            // Clean 2-Tab Segmented Switcher (Assets vs Liabilities — spacious, zero crowding!)
                            AppleSegmentedBar(
                                items = listOf(
                                    "ASSETS" to "${t("资产分布", "家底分布")} (${assetAccounts.size})",
                                    "LIAB" to "${t("负债结构", "欠款结构")} (${liabAccounts.size})"
                                ),
                                selectedKey = overviewTab,
                                onSelect = { overviewTab = it }
                            )

                            val listToShow = if (overviewTab == "ASSETS") assetAccounts else liabAccounts
                            val denomTotal = if (overviewTab == "ASSETS") k.totalAssets else k.totalLiab
                            val barColor = if (overviewTab == "ASSETS") palette.accent else palette.negative

                            if (listToShow.isEmpty()) {
                                AppleCard(cornerRadius = 18.dp, padding = 20.dp) {
                                    Text(
                                        text = if (overviewTab == "ASSETS") "暂无资产余额记录" else "当前零负债",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.ink3
                                    )
                                }
                            } else {
                                AppleAccountListCard(
                                    items = listToShow,
                                    total = denomTotal,
                                    barColor = barColor,
                                    masked = masked
                                )
                            }
                        }
                    }
                }
            }

            item(key = "bottom_space") { Spacer(Modifier.height(10.dp)) }
        }
    }
}

@Composable
private fun EditorialStat(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    val palette = LocalP10kPalette.current
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(label, fontSize = 11.5.sp, color = palette.ink3)
        Text(
            text = value,
            style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
            color = valueColor,
            maxLines = 1
        )
    }
}

@Composable
private fun VerticalHairline(color: Color) {
    Box(
        modifier = Modifier
            .width(0.5.dp)
            .height(26.dp)
            .background(color)
    )
}

@Composable
private fun BentoMetricTile(
    modifier: Modifier,
    title: String,
    value: String,
    valueColor: Color,
    caption: String
) {
    val palette = LocalP10kPalette.current
    AppleCard(modifier = modifier, cornerRadius = 18.dp, padding = 14.dp) {
        Text(title, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = palette.ink2)
        Spacer(Modifier.height(5.dp))
        Text(
            text = value,
            style = TextStyle(
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp,
                fontFeatureSettings = "tnum"
            ),
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = caption,
            style = TextStyle(fontSize = 11.sp, fontFeatureSettings = "tnum"),
            color = palette.ink3,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AppleAccountListCard(
    items: List<AccountCacheEntity>,
    total: Double,
    barColor: Color,
    masked: Boolean
) {
    val palette = LocalP10kPalette.current
    val denom = abs(total).coerceAtLeast(1.0)

    AppleCard(cornerRadius = 18.dp, padding = 0.dp) {
        items.forEachIndexed { idx, acc ->
            val vis = CategoryVisuals.forAccount(acc.account, acc.row, palette)
            val pct = (abs(acc.balance) / denom).toFloat().coerceIn(0f, 1f)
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
                        .background(vis.color.copy(alpha = if (palette.isDark) 0.22f else 0.13f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(vis.icon, contentDescription = null, tint = vis.color, modifier = Modifier.size(18.dp))
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = acc.name,
                            style = MaterialTheme.typography.bodyMedium,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = palette.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        )
                        Text(
                            text = MoneyFmt.amount(acc.balance, masked),
                            style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                            color = palette.ink
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(3.5.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(palette.well)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(pct)
                                    .height(3.5.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(barColor.copy(alpha = 0.8f))
                            )
                        }
                        Text(
                            text = MoneyFmt.pct(pct.toDouble()),
                            style = TextStyle(fontSize = 10.5.sp, fontFeatureSettings = "tnum"),
                            color = palette.ink3
                        )
                    }
                }
            }
            if (idx != items.lastIndex) {
                HorizontalDivider(
                    modifier = Modifier.padding(start = 60.dp),
                    thickness = 0.5.dp,
                    color = palette.border
                )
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
    masked: Boolean,
    onExpand: (() -> Unit)?
) {
    val palette = LocalP10kPalette.current

    AppleCard(cornerRadius = 20.dp, padding = 16.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = palette.ink)
                Spacer(Modifier.height(2.dp))
                Text(subtitle, fontSize = 11.5.sp, color = palette.ink3)
            }
            if (onExpand != null) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.canvas)
                        .clickable(onClick = onExpand)
                        .padding(horizontal = 9.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Rounded.OpenInFull, contentDescription = "展开", tint = palette.accent, modifier = Modifier.size(13.dp))
                    Text("全屏", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = palette.accent)
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        HorizontalDivider(thickness = 1.2.dp, color = palette.ink.copy(alpha = 0.7f))

        if (rows.isEmpty()) {
            Spacer(Modifier.height(16.dp))
            Text("下拉刷新以拉取最新 5 张表完整明细。", style = MaterialTheme.typography.bodySmall, color = palette.ink3)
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
                        fontSize = 12.sp,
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
                        Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = palette.ink)
                        Text(
                            text = row.value?.let { MoneyFmt.accounting(it, masked, withSymbol = true) } ?: "—",
                            style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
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
                        Text(label, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = palette.ink)
                        Text(
                            text = row.value?.let { MoneyFmt.accounting(it, masked, withSymbol = true) } ?: "—",
                            style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                            color = palette.accent
                        )
                    }
                    HorizontalDivider(thickness = 1.4.dp, color = palette.ink.copy(alpha = 0.7f))
                }
                "pct" -> {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(label, fontSize = 12.5.sp, color = palette.ink3)
                        Text(
                            text = row.value?.let { MoneyFmt.pct(it) } ?: "—",
                            style = TextStyle(fontSize = 12.5.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"),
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
                            .padding(horizontal = 8.dp, vertical = 6.5.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(label, fontSize = 13.sp, color = palette.ink2)
                        Text(
                            text = row.value?.let { MoneyFmt.accounting(it, masked) } ?: "—",
                            style = TextStyle(fontSize = 13.sp, fontFeatureSettings = "tnum"),
                            color = palette.ink
                        )
                    }
                }
            }
        }
    }
}
