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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal10k.app.DiagramFullscreenActivity
import com.personal10k.app.data.local.AccountCacheEntity
import com.personal10k.app.data.remote.MobileSnapshotDto
import com.personal10k.app.data.remote.MobileStatementRowDto
import com.personal10k.app.ui.components.StringDiagramCard
import com.personal10k.app.ui.theme.AppleCard
import com.personal10k.app.ui.theme.AppleSectionHeader
import com.personal10k.app.ui.theme.AppleSegmentedBar
import com.personal10k.app.ui.theme.CategoryVisuals
import com.personal10k.app.ui.theme.LocalP10kPalette
import com.personal10k.app.ui.theme.MoneyFmt
import java.util.Locale
import kotlin.math.abs

data class StatementSpec(
    val code: String,
    val title: String,
    val enTag: String,
    val periodCol: String,
    val rows: List<MobileStatementRowDto>
)

fun buildStatementSpec(node: String, snap: MobileSnapshotDto, plainTerm: Boolean): StatementSpec {
    fun t(std: String, plain: String) = if (plainTerm) plain else std
    return when (node) {
        "IS" -> StatementSpec("IS", t("合并利润表", "收支损益表"), "Statements of Operations", snap.diagram.periodLabel, snap.statements.IS)
        "CI" -> StatementSpec("CI", t("合并综合收益表", "含浮盈总盈亏表"), "Comprehensive Income", snap.diagram.periodLabel, snap.statements.CI)
        "BS" -> StatementSpec("BS", t("合并资产负债表", "资产与欠款快照"), "Balance Sheet", snap.asOfDate, snap.statements.BS)
        "NW" -> StatementSpec("NW", t("合并股东权益变动表", "净资产变动表"), "Shareholders' Equity", snap.diagram.periodLabel, snap.statements.NW)
        else -> StatementSpec("CF", t("合并现金流量表", "现金进出流水表"), "Cash Flows", snap.diagram.periodLabel, snap.statements.CF)
    }
}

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
    val context = LocalContext.current
    var selectedNode by remember { mutableStateOf<String?>(null) } // null = all, else IS/CI/NW/CF/BS
    var fullSheetNode by remember { mutableStateOf<String?>(null) }
    var overviewMode by remember { mutableStateOf("10K") } // "10K" | "ACCOUNTS"

    fun t(std: String, plain: String) = if (plainTerm) plain else std
    fun buildSpec(node: String, snap: MobileSnapshotDto): StatementSpec = buildStatementSpec(node, snap, plainTerm)

    // Fullscreen iOS Modal Bottom Sheet for deep-reading a Form 10-K statement
    if (fullSheetNode != null && snapshot != null) {
        val spec = buildSpec(fullSheetNode!!, snapshot)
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
                Form10KStatementCard(
                    spec = spec,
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
                    "下拉刷新即可同步完整 String Diagram 与 5 张 Form 10-K 报表。",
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
        // Standard Apple Form 10-K 5-statement order: IS -> CI -> BS -> NW(EQ) -> CF
        val allFiveSpecs = remember(snapshot, plainTerm) {
            listOf("IS", "CI", "BS", "NW", "CF").map { buildSpec(it, snapshot) }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Airy Apple Editorial Net Worth Header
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
                                text = "${snapshot.asOfDate} · ${if (snapshot.valid && snapshot.maxDiff == 0.0) "试算平衡" else "待核对"}",
                                style = TextStyle(fontSize = 11.5.sp, fontFeatureSettings = "tnum"),
                                color = palette.ink3
                            )
                        }
                    }

                    Spacer(Modifier.height(2.dp))

                    Text(
                        text = MoneyFmt.amount(k.totalEquity, masked),
                        style = TextStyle(
                            fontSize = 36.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-1.1).sp,
                            fontFeatureSettings = "tnum"
                        ),
                        color = palette.ink,
                        maxLines = 1
                    )

                    Spacer(Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        EditorialStat(t("总资产", "总家底"), MoneyFmt.wan(k.totalAssets, masked), palette.ink, Modifier.weight(1f))
                        VerticalHairline(palette.border)
                        EditorialStat(t("总负债", "总欠款"), MoneyFmt.wan(k.totalLiab, masked), palette.negative, Modifier.weight(1f).padding(start = 12.dp))
                        VerticalHairline(palette.border)
                        EditorialStat(t("流动净钱", "可动用"), MoneyFmt.wan(k.liquidNetFinancial, masked), palette.accent, Modifier.weight(1f).padding(start = 12.dp))
                    }
                }
            }

            // 2. Full 1:1 Desktop-Fidelity Scrollable & Landscape-Fullscreen String Diagram
            item(key = "string_diagram") {
                StringDiagramCard(
                    diagram = snapshot.diagram,
                    selectedNode = selectedNode,
                    plainTerm = plainTerm,
                    masked = masked,
                    onSelectNode = { selectedNode = it },
                    onOpenFullStatement = { fullSheetNode = it },
                    onLaunchLandscape = { DiagramFullscreenActivity.launch(context, selectedNode) }
                )
            }

            // 3. View Switcher when no single node is pinned (Form 10-K Five Statements vs Account Breakdown)
            if (selectedNode == null) {
                item(key = "mode_switch") {
                    AppleSegmentedBar(
                        items = listOf(
                            "10K" to "Form 10-K 主表",
                            "ACCOUNTS" to t("科目明细分布", "账户余额明细")
                        ),
                        selectedKey = overviewMode,
                        onSelect = { overviewMode = it }
                    )
                }
            }

            // 4. Form 10-K Statements OR Account Breakdown
            item(key = "body_panel") {
                AnimatedContent(
                    targetState = selectedNode ?: overviewMode,
                    transitionSpec = {
                        (fadeIn() + slideInVertically { it / 18 }) togetherWith fadeOut()
                    },
                    label = "briefBody"
                ) { stateKey ->
                    when {
                        selectedNode != null -> {
                            val spec = buildSpec(selectedNode!!, snapshot)
                            Form10KStatementCard(
                                spec = spec,
                                plainTerm = plainTerm,
                                masked = masked,
                                onExpand = { fullSheetNode = selectedNode }
                            )
                        }
                        stateKey == "10K" -> {
                            // Authentic Apple Form 10-K combined 5-statement vertical deck
                            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                allFiveSpecs.forEach { spec ->
                                    Form10KStatementCard(
                                        spec = spec,
                                        plainTerm = plainTerm,
                                        masked = masked,
                                        onExpand = { fullSheetNode = spec.code }
                                    )
                                }
                            }
                        }
                        else -> {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                                        title = t("负债率 / 流动比", "欠款比 / 短期覆盖"),
                                        value = MoneyFmt.pct(k.debtRatio),
                                        valueColor = palette.ink,
                                        caption = "流动比 ${k.currentRatio?.let { String.format(Locale.US, "%.2fx", it) } ?: "—"} · 现金 ${MoneyFmt.wan(k.cashTotal, masked)}"
                                    )
                                }

                                if (assetAccounts.isNotEmpty()) {
                                    Column {
                                        AppleSectionHeader(
                                            t("资产科目明细", "家底账户分布"),
                                            trailing = MoneyFmt.amount(k.totalAssets, masked)
                                        )
                                        AppleAccountListCard(assetAccounts, k.totalAssets, palette.accent, masked)
                                    }
                                }
                                if (liabAccounts.isNotEmpty()) {
                                    Column {
                                        AppleSectionHeader(
                                            t("负债科目明细", "欠款与分期明细"),
                                            trailing = MoneyFmt.amount(k.totalLiab, masked)
                                        )
                                        AppleAccountListCard(liabAccounts, k.totalLiab, palette.negative, masked)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item(key = "bottom_space") { Spacer(Modifier.height(10.dp)) }
        }
    }
}

/**
 * Authentic SEC / Apple Form 10-K Three-Line Financial Statement Table:
 *   - Top 1.5dp dark rule under header row ("科目" | Period)
 *   - Indented line items with subtle zebra striping & tabular numerals (tnum)
 *   - Currency symbol "¥" strictly on first data row and grand totals
 *   - Numeric-column-only single rule above subtotals
 *   - Numeric-column-only top rule + iconic double underline on grand totals
 *   - Negative figures formatted in accounting parentheses (1,234.56)
 */
@Composable
fun Form10KStatementCard(
    spec: StatementSpec,
    plainTerm: Boolean,
    masked: Boolean,
    onExpand: (() -> Unit)?
) {
    val palette = LocalP10kPalette.current
    val ruleInk = if (palette.isDark) Color(0xFFE5E5EA) else Color(0xFF111113)
    val zebraBg = if (palette.isDark) Color(0xFF23252C) else Color(0xFFF4F6F9)
    val numColWidth = 126.dp

    AppleCard(cornerRadius = 18.dp, padding = 16.dp) {
        // Statement title header matching Web `.stmt-block-head`
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = spec.title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.2).sp,
                    color = palette.ink
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${spec.enTag} · CNY 元",
                    fontSize = 10.5.sp,
                    fontFamily = FontFamily.Monospace,
                    color = palette.ink3
                )
            }
            if (onExpand != null) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.canvas)
                        .clickable(onClick = onExpand)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Rounded.OpenInFull, contentDescription = "全屏阅读", tint = palette.ink2, modifier = Modifier.size(14.dp))
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Three-Line Table Column Header Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("科目", fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = palette.ink3)
            Text(
                text = spec.periodCol,
                style = TextStyle(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                color = palette.ink2,
                textAlign = TextAlign.End,
                modifier = Modifier.width(numColWidth)
            )
        }
        HorizontalDivider(thickness = 1.5.dp, color = ruleInk)

        if (spec.rows.isEmpty()) {
            Spacer(Modifier.height(14.dp))
            Text("下拉刷新拉取最新报表数据。", fontSize = 12.5.sp, color = palette.ink3)
            return@AppleCard
        }

        var zebraIdx = 0
        var seenFirstItem = false

        spec.rows.forEach { row ->
            val label = if (plainTerm) row.labelPlain.ifBlank { row.labelStd } else row.labelStd
            when (row.kind) {
                "group" -> {
                    zebraIdx = 0
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = label,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.ink2,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 3.dp)
                    )
                }

                "subtotal" -> {
                    zebraIdx = 0
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Text(
                            text = label,
                            fontSize = 12.8.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.ink,
                            modifier = Modifier.weight(1f).padding(vertical = 7.dp, horizontal = 0.dp)
                        )
                        Column(
                            modifier = Modifier.width(numColWidth),
                            horizontalAlignment = Alignment.End
                        ) {
                            HorizontalDivider(thickness = 0.9.dp, color = ruleInk.copy(alpha = 0.78f))
                            Text(
                                text = row.value?.let { MoneyFmt.accounting(it, masked) } ?: "—",
                                style = TextStyle(fontSize = 12.8.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                                color = palette.ink,
                                textAlign = TextAlign.End,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp)
                            )
                        }
                    }
                }

                "total" -> {
                    zebraIdx = 0
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Text(
                            text = label,
                            fontSize = 13.2.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.ink,
                            modifier = Modifier.weight(1f).padding(vertical = 8.dp)
                        )
                        Column(
                            modifier = Modifier.width(numColWidth),
                            horizontalAlignment = Alignment.End
                        ) {
                            HorizontalDivider(thickness = 1.dp, color = ruleInk)
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "¥",
                                    fontSize = 11.5.sp,
                                    color = palette.ink3
                                )
                                Text(
                                    text = row.value?.let { MoneyFmt.accounting(it, masked) } ?: "—",
                                    style = TextStyle(fontSize = 13.2.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                                    color = palette.ink,
                                    textAlign = TextAlign.End
                                )
                            }
                            // Iconic Form 10-K double underline (border-bottom: 3px double)
                            HorizontalDivider(thickness = 1.dp, color = ruleInk)
                            Spacer(Modifier.height(2.dp))
                            HorizontalDivider(thickness = 1.dp, color = ruleInk)
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                }

                "pct" -> {
                    zebraIdx = 0
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(label, fontSize = 12.sp, color = palette.ink3)
                        Text(
                            text = row.value?.let { MoneyFmt.pct(it) } ?: "—",
                            style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"),
                            color = palette.ink2,
                            textAlign = TextAlign.End,
                            modifier = Modifier.width(numColWidth)
                        )
                    }
                }

                else -> {
                    val showCurr = !seenFirstItem
                    seenFirstItem = true
                    val isZebra = zebraIdx % 2 == 0
                    zebraIdx++
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (isZebra) zebraBg else Color.Transparent)
                            .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = label,
                            fontSize = 12.8.sp,
                            color = palette.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        )
                        Row(
                            modifier = Modifier.width(numColWidth),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (showCurr) "¥" else "",
                                fontSize = 11.sp,
                                color = palette.ink3
                            )
                            Text(
                                text = row.value?.let { MoneyFmt.accounting(it, masked) } ?: "—",
                                style = TextStyle(fontSize = 12.8.sp, fontFeatureSettings = "tnum"),
                                color = palette.ink,
                                textAlign = TextAlign.End
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorialStat(label: String, value: String, valueColor: Color, modifier: Modifier = Modifier) {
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
    Box(modifier = Modifier.width(0.5.dp).height(26.dp).background(color))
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
            style = TextStyle(fontSize = 19.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp, fontFeatureSettings = "tnum"),
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(4.dp))
        Text(caption, style = TextStyle(fontSize = 11.sp, fontFeatureSettings = "tnum"), color = palette.ink3, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(modifier = Modifier.weight(1f).height(3.5.dp).clip(RoundedCornerShape(3.dp)).background(palette.well)) {
                            Box(modifier = Modifier.fillMaxWidth(pct).height(3.5.dp).clip(RoundedCornerShape(3.dp)).background(barColor.copy(alpha = 0.8f)))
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
                HorizontalDivider(modifier = Modifier.padding(start = 60.dp), thickness = 0.5.dp, color = palette.border)
            }
        }
    }
}
