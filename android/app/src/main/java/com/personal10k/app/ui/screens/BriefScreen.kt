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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.OpenInFull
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
import androidx.compose.runtime.rememberCoroutineScope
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
import com.personal10k.app.ui.theme.AccountBadge
import com.personal10k.app.ui.theme.AppleCard
import com.personal10k.app.ui.theme.AppleSectionHeader
import com.personal10k.app.ui.theme.AppleSegmentedBar
import com.personal10k.app.ui.theme.CategoryVisuals
import com.personal10k.app.ui.theme.LocalP10kPalette
import com.personal10k.app.ui.theme.MoneyFmt
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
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
    isMutating: Boolean,
    onSyncNow: () -> Unit,
    onSelectPeriod: (String) -> Unit,
    onClosePeriod: (endDate: String, label: String, onSuccess: () -> Unit) -> Unit,
    onReopenLastPeriod: (onSuccess: () -> Unit) -> Unit
) {
    val palette = LocalP10kPalette.current
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var selectedNode by remember { mutableStateOf<String?>(null) } // null = all, else IS/CI/NW/CF/BS
    var fullSheetNode by remember { mutableStateOf<String?>(null) }
    var overviewMode by remember { mutableStateOf("10K") } // "10K" | "ACCOUNTS" | "HEALTH"
    var showPeriodSheet by remember { mutableStateOf(false) }
    var showCloseDatePicker by remember { mutableStateOf(false) }
    var showReopenConfirm by remember { mutableStateOf(false) }
    var closeDate by remember { mutableStateOf(LocalDate.now()) }
    var closeLabel by remember { mutableStateOf("") }

    fun t(std: String, plain: String) = if (plainTerm) plain else std
    fun buildSpec(node: String, snap: MobileSnapshotDto): StatementSpec = buildStatementSpec(node, snap, plainTerm)

    if (showCloseDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = closeDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { showCloseDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { ms ->
                        closeDate = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
                    }
                    showCloseDatePicker = false
                }) { Text("完成") }
            },
            dismissButton = { TextButton(onClick = { showCloseDatePicker = false }) { Text("取消") } }
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (showReopenConfirm) {
        AlertDialog(
            onDismissRequest = { showReopenConfirm = false },
            title = { Text("撤销最近一次账期冻结？") },
            text = { Text("将解除最近一次结算锁定，之后可以重新补录或修改该账期内的流水。") },
            confirmButton = {
                TextButton(
                    enabled = !isMutating,
                    onClick = {
                        showReopenConfirm = false
                        onReopenLastPeriod { showPeriodSheet = false }
                    }
                ) { Text("确认撤销", color = palette.negative) }
            },
            dismissButton = { TextButton(onClick = { showReopenConfirm = false }) { Text("取消") } }
        )
    }

    if (showPeriodSheet && snapshot != null) {
        ModalBottomSheet(
            onDismissRequest = { showPeriodSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = palette.canvas
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("报告账期", style = MaterialTheme.typography.titleMedium, color = palette.ink, modifier = Modifier.padding(start = 6.dp))

                AppleCard(cornerRadius = 18.dp, padding = 0.dp) {
                    snapshot.periods.forEachIndexed { idx, p ->
                        val active = p.key == snapshot.activePeriodKey
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (active) palette.accentSoft.copy(alpha = 0.5f) else Color.Transparent)
                                .clickable {
                                    showPeriodSheet = false
                                    onSelectPeriod(p.key)
                                }
                                .padding(horizontal = 16.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (p.locked) {
                                Icon(Icons.Rounded.Lock, contentDescription = null, tint = palette.accent, modifier = Modifier.size(16.dp))
                            }
                            Text(
                                text = p.label,
                                fontSize = 15.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (active) palette.accent else palette.ink,
                                modifier = Modifier.weight(1f)
                            )
                            if (p.startDate.length >= 10 && p.endDate.length >= 10) {
                                Text(
                                    text = "${p.startDate.substring(5)} ~ ${p.endDate.substring(5)}",
                                    style = TextStyle(fontSize = 12.sp, fontFeatureSettings = "tnum"),
                                    color = palette.ink2
                                )
                            }
                            if (active) {
                                Icon(Icons.Rounded.Check, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                            }
                        }
                        if (idx != snapshot.periods.lastIndex) {
                            HorizontalDivider(modifier = Modifier.padding(start = 16.dp), thickness = 0.5.dp, color = palette.border)
                        }
                    }
                }

                Text("结算冻结", style = MaterialTheme.typography.titleMedium, color = palette.ink, modifier = Modifier.padding(start = 6.dp))

                AppleCard(cornerRadius = 18.dp, padding = 16.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("已冻结至", fontSize = 14.sp, color = palette.ink2)
                        Text(
                            text = snapshot.closedThrough ?: "尚未冻结",
                            style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                            color = if (snapshot.closedThrough != null) palette.accent else palette.ink
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.canvas)
                            .clickable { showCloseDatePicker = true }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.CalendarToday, contentDescription = null, tint = palette.accent, modifier = Modifier.size(16.dp))
                            Text("本次结算截止日", fontSize = 14.sp, color = palette.ink)
                        }
                        Text(
                            text = closeDate.toString(),
                            style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                            color = palette.accent
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = closeLabel,
                        onValueChange = { closeLabel = it },
                        label = { Text("报告期名称（选填）") },
                        placeholder = { Text("例如：2026年12月结") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = {
                            onClosePeriod(closeDate.toString(), closeLabel.trim()) {
                                closeLabel = ""
                                showPeriodSheet = false
                            }
                        },
                        enabled = !isMutating,
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                        shape = RoundedCornerShape(13.dp)
                    ) {
                        Text(if (isMutating) "正在冻结并保存快照..." else "冻结该账期", fontWeight = FontWeight.SemiBold)
                    }
                    if (snapshot.closedThrough != null) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { showReopenConfirm = true },
                            enabled = !isMutating,
                            modifier = Modifier.fillMaxWidth().height(44.dp),
                            shape = RoundedCornerShape(13.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.negative)
                        ) {
                            Text("撤销最近一次冻结")
                        }
                    }
                }
            }
        }
    }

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
                Text("暂无本地财报数据", style = MaterialTheme.typography.titleMedium, color = palette.ink)
                Spacer(Modifier.height(8.dp))
                Text(
                    "下拉刷新即可同步资金流向图与完整财务报表。",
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
        val healthReport = remember(snapshot, plainTerm) {
            FinancialHealthAnalyzer.analyze(snapshot, plainTerm)
        }

        LazyColumn(
            state = listState,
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
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = t("净资产", "净身家"),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = palette.ink2
                            )
                            val healthColor = when (healthReport.level) {
                                HealthLevel.GOOD -> palette.positive
                                HealthLevel.WARN -> palette.warn
                                HealthLevel.RISK -> palette.negative
                                HealthLevel.NEUTRAL -> palette.ink2
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(healthColor.copy(alpha = 0.12f))
                                    .clickable {
                                        selectedNode = null
                                        overviewMode = "HEALTH"
                                        scope.launch { listState.animateScrollToItem(2) }
                                    }
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "${healthReport.grade} ${healthReport.score}",
                                    style = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                                    color = healthColor
                                )
                            }
                            val balanced = snapshot.valid && snapshot.maxDiff == 0.0
                            if (!balanced) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(palette.warn.copy(alpha = 0.14f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "有差额",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = palette.warn
                                    )
                                }
                            }
                        }

                        val activeOpt = snapshot.periods.firstOrNull { it.key == snapshot.activePeriodKey }
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(palette.surface)
                                .clickable { showPeriodSheet = true }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (activeOpt?.locked == true) {
                                Icon(Icons.Rounded.Lock, contentDescription = null, tint = palette.accent, modifier = Modifier.size(12.dp))
                            }
                            Text(
                                text = snapshot.activePeriodLabel.ifBlank { "本期实时" },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = palette.ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = palette.ink2, modifier = Modifier.size(15.dp))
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
                        EditorialStat(t("净流动资金", "可用活钱"), MoneyFmt.wan(k.liquidNetFinancial, masked), palette.accent, Modifier.weight(1f).padding(start = 12.dp))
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

            // 3. View Switcher when no single node is pinned (Form 10-K vs Accounts vs Health)
            if (selectedNode == null) {
                item(key = "mode_switch") {
                    AppleSegmentedBar(
                        items = listOf(
                            "10K" to t("Form 10-K", "账单报表"),
                            "ACCOUNTS" to t("账户明细", "账户余额"),
                            "HEALTH" to "财务健康"
                        ),
                        selectedKey = overviewMode,
                        onSelect = { overviewMode = it }
                    )
                }
            }

            // 4. Form 10-K Statements OR Account Breakdown OR Static Health Analysis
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
                        stateKey == "HEALTH" -> {
                            FinancialHealthPanel(
                                report = healthReport,
                                masked = masked
                            )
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
                                        valueColor = if (k.mtdNetIncome >= 0) palette.positive else palette.negative
                                    )
                                    BentoMetricTile(
                                        modifier = Modifier.weight(1f),
                                        title = t("资产负债率", "欠款比例"),
                                        value = MoneyFmt.pct(k.debtRatio),
                                        valueColor = palette.ink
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
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = spec.title,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.2).sp,
                color = palette.ink,
                modifier = Modifier.weight(1f)
            )
            if (onExpand != null) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.canvas)
                        .clickable(onClick = onExpand)
                        .padding(horizontal = 8.dp, vertical = 5.dp)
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
                            maxLines = 2,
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
    valueColor: Color
) {
    val palette = LocalP10kPalette.current
    AppleCard(modifier = modifier, cornerRadius = 18.dp, padding = 14.dp) {
        Text(title, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = palette.ink2)
        Spacer(Modifier.height(6.dp))
        Text(
            text = value,
            style = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp, fontFeatureSettings = "tnum"),
            color = valueColor,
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
            val pct = (abs(acc.balance) / denom).toFloat().coerceIn(0f, 1f)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AccountBadge(
                    account = acc.account,
                    name = acc.name,
                    row = acc.row,
                    size = 36.dp,
                    cornerRadius = 10.dp
                )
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
                    Box(modifier = Modifier.fillMaxWidth().height(3.5.dp).clip(RoundedCornerShape(3.dp)).background(palette.well)) {
                        Box(modifier = Modifier.fillMaxWidth(pct).height(3.5.dp).clip(RoundedCornerShape(3.dp)).background(barColor.copy(alpha = 0.8f)))
                    }
                }
            }
            if (idx != items.lastIndex) {
                HorizontalDivider(modifier = Modifier.padding(start = 60.dp), thickness = 0.5.dp, color = palette.border)
            }
        }
    }
}

@Composable
private fun FinancialHealthPanel(
    report: FinancialHealthReport,
    masked: Boolean
) {
    val palette = LocalP10kPalette.current

    fun levelColor(level: HealthLevel): Color = when (level) {
        HealthLevel.GOOD -> palette.positive
        HealthLevel.WARN -> palette.warn
        HealthLevel.RISK -> palette.negative
        HealthLevel.NEUTRAL -> palette.ink3
    }

    val scoreColor = levelColor(report.level)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 1. Overall Score Card + Risk Alerts (only when anomalies exist)
        AppleCard(cornerRadius = 18.dp, padding = 16.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = report.score.toString(),
                        style = TextStyle(
                            fontSize = 34.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-1.0).sp,
                            fontFeatureSettings = "tnum"
                        ),
                        color = scoreColor
                    )
                    Text(
                        text = "/100",
                        style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"),
                        color = palette.ink3,
                        modifier = Modifier.padding(bottom = 5.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(scoreColor.copy(alpha = 0.14f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = report.grade,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = scoreColor
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(palette.well)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth((report.score / 100f).coerceIn(0f, 1f))
                        .height(6.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(scoreColor)
                )
            }

            if (report.alerts.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(thickness = 0.5.dp, color = palette.border)
                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    report.alerts.forEach { alert ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(palette.negative)
                            )
                            Text(
                                text = alert,
                                fontSize = 13.sp,
                                color = palette.ink,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // 2. Asset Allocation Proportion Bar
        if (report.allocations.isNotEmpty()) {
            AppleCard(cornerRadius = 18.dp, padding = 16.dp) {
                Text(
                    text = "资产配置",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.ink
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(5.dp)),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    report.allocations.forEach { slice ->
                        Box(
                            modifier = Modifier
                                .weight(slice.pct.coerceAtLeast(0.015f))
                                .height(8.dp)
                                .background(slice.color)
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    report.allocations.forEach { slice ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(slice.color)
                            )
                            Text(
                                text = slice.label,
                                fontSize = 13.5.sp,
                                color = palette.ink,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = String.format(Locale.US, "%.1f%%", slice.pct * 100f),
                                style = TextStyle(fontSize = 12.5.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"),
                                color = palette.ink2
                            )
                            Text(
                                text = MoneyFmt.wan(slice.amount, masked),
                                style = TextStyle(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                                color = palette.ink,
                                textAlign = TextAlign.End,
                                modifier = Modifier.width(68.dp)
                            )
                        }
                    }
                }
            }
        }

        // 3. Core Static Ratios (Grouped iOS Card, zero gray paragraphs)
        AppleCard(cornerRadius = 18.dp, padding = 0.dp) {
            report.metrics.forEachIndexed { idx, m ->
                val c = levelColor(m.level)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 13.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = m.title,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = palette.ink
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(c.copy(alpha = 0.12f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = m.badge,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = c
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = m.valueText,
                            style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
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
                                .fillMaxWidth(m.ratio01.coerceIn(0f, 1f))
                                .height(4.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(c.copy(alpha = 0.85f))
                        )
                    }
                }
                if (idx != report.metrics.lastIndex) {
                    HorizontalDivider(modifier = Modifier.padding(start = 16.dp), thickness = 0.5.dp, color = palette.border)
                }
            }
        }
    }
}
