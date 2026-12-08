package com.personal10k.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material.icons.rounded.VerticalAlignTop
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal10k.app.data.local.AccountCacheEntity
import com.personal10k.app.ui.theme.AccountBadge
import com.personal10k.app.ui.theme.AppleCard
import com.personal10k.app.ui.theme.AppleIconBadge
import com.personal10k.app.ui.theme.AppleSegmentedBar
import com.personal10k.app.ui.theme.LocalP10kPalette
import com.personal10k.app.ui.theme.MoneyFmt
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

private data class TxTypeSpec(
    val code: String,
    val stdLabel: String,
    val plainLabel: String,
    val icon: ImageVector = Icons.Rounded.Receipt,
    val badgeColor: Color = Color(0xFF007AFF),
    val needsCategory: Boolean = true,
    val needsPayAccount: Boolean = true,
    val allowNegative: Boolean = false
)

private val PRIMARY_TYPES = listOf(
    TxTypeSpec("expense", "支出", "支出"),
    TxTypeSpec("income", "收入", "收入"),
    TxTypeSpec("transfer", "划转", "转账")
)

private val MORE_TYPES = listOf(
    TxTypeSpec("debt_repay", "偿还负债", "还债", Icons.Rounded.AccountBalance, Color(0xFFFF9500)),
    TxTypeSpec("reimburse_pay", "应收垫付", "报销垫付", Icons.Rounded.Receipt, Color(0xFF007AFF), needsCategory = false),
    TxTypeSpec("reimburse_get", "应收回款", "报销回款", Icons.Rounded.Payments, Color(0xFF34C759), needsCategory = false),
    TxTypeSpec("mtm_stock", "股票 OCI 重估", "股票浮盈亏", Icons.Rounded.ShowChart, Color(0xFF5856D6), needsCategory = false, needsPayAccount = false, allowNegative = true),
    TxTypeSpec("mtm_ins", "保单 OCI 重估", "保单估值变动", Icons.Rounded.Shield, Color(0xFF30B0C7), needsCategory = false, needsPayAccount = false, allowNegative = true)
)

private data class PickerAccount(
    val account: String,
    val name: String,
    val cleanName: String,
    val row: String,
    val balance: Double? = null
)

private val FALLBACK_PAY = listOf(
    PickerAccount("Assets:Cash:WeChat", "微信零钱", "微信零钱", "A_CASH"),
    PickerAccount("Assets:Cash:CMB:ZhaoZhaoBao", "招行朝朝宝", "招行朝朝宝", "A_MMF"),
    PickerAccount("Assets:Cash:CMB", "招商银行活期", "招商银行活期", "A_CASH"),
    PickerAccount("Liabilities:CreditCard:CMB", "信用卡应付账款", "招行信用卡", "L_CC"),
    PickerAccount("Liabilities:ShortTerm:Meituan", "美团月付/账单", "美团月付", "L_PAYABLE"),
    PickerAccount("Assets:Cash:Alipay", "支付宝余额", "支付宝余额", "A_CASH")
)

private val FALLBACK_EXPENSE = listOf(
    PickerAccount("Expenses:Living:Food", "基础饮食与生鲜", "基础饮食与生鲜", "X_FOOD"),
    PickerAccount("Expenses:Living:Transport", "通勤与交通", "通勤与交通", "X_TRANSPORT"),
    PickerAccount("Expenses:Living:Housing", "租房、水电与通讯", "租房、水电与通讯", "X_HOUSING"),
    PickerAccount("Expenses:Living:Health", "医疗与消费型保险", "医疗与消费型保险", "X_HEALTH"),
    PickerAccount("Expenses:OpEx:Growth", "学习与软件/AI订阅", "学习与软件/AI订阅", "X_GROWTH"),
    PickerAccount("Expenses:OpEx:Lifestyle", "购物、社交与娱乐", "购物、社交与娱乐", "X_LIFESTYLE"),
    PickerAccount("Expenses:OpEx:Travel", "旅行与度假", "旅行与度假", "X_TRAVEL")
)

private val FALLBACK_INCOME = listOf(
    PickerAccount("Income:Salary", "工资薪金", "工资薪金", "R_SALARY"),
    PickerAccount("Income:Bonus", "年终奖与绩效", "年终奖与绩效", "R_BONUS"),
    PickerAccount("Income:Investment:Dividend", "利息与股息收入", "利息与股息收入", "R_DIVIDEND"),
    PickerAccount("Income:Side", "副业与其他收入", "副业与其他收入", "R_SIDE")
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordScreen(
    accounts: List<AccountCacheEntity>,
    accountOrder: List<String>,
    plainTerm: Boolean,
    masked: Boolean,
    onUpdateAccountOrder: (List<String>) -> Unit,
    onSave: (
        date: String,
        type: String,
        payee: String,
        memo: String,
        amount: Double,
        category: String,
        payAccount: String,
        onSaved: () -> Unit
    ) -> Unit
) {
    val palette = LocalP10kPalette.current
    val haptic = LocalHapticFeedback.current

    var selectedType by remember { mutableStateOf(PRIMARY_TYPES[0]) }
    var date by remember { mutableStateOf(LocalDate.now()) }
    var expr by remember { mutableStateOf("") }
    var payee by remember { mutableStateOf("") }
    var memo by remember { mutableStateOf("") }

    var showMoreTypesSheet by remember { mutableStateOf(false) }
    var showCategorySheet by remember { mutableStateOf(false) }
    var showAccountSheet by remember { mutableStateOf(false) }
    var reorderAccountsMode by remember { mutableStateOf(false) }
    var showMemoSheet by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }

    fun applyOrder(list: List<PickerAccount>): List<PickerAccount> {
        if (accountOrder.isEmpty()) return list
        val rank = accountOrder.withIndex().associate { it.value to it.index }
        return list.sortedWith(compareBy<PickerAccount> { rank[it.account] ?: Int.MAX_VALUE })
    }

    val payOptions = remember(accounts, selectedType.code, accountOrder) {
        val fromDb = when (selectedType.code) {
            "expense", "reimburse_pay" -> accounts.filter { it.row in setOf("A_CASH", "A_MMF", "L_CC", "L_PAYABLE") }
            "income", "reimburse_get", "debt_repay", "transfer" -> accounts.filter { it.row in setOf("A_CASH", "A_MMF", "A_SHORT_INV", "A_EQUITY") }
            else -> emptyList()
        }.map { PickerAccount(it.account, it.name, cleanDisplayName(it.name), it.row, it.balance) }
        applyOrder(fromDb.ifEmpty { FALLBACK_PAY })
    }

    val categoryOptions = remember(accounts, selectedType.code, accountOrder) {
        val fromDb = when (selectedType.code) {
            "expense" -> accounts.filter { it.root == "Expenses" && it.row != "X_DEP" }
            "income" -> accounts.filter { it.root == "Income" }
            "debt_repay" -> accounts.filter { it.root == "Liabilities" }
            "transfer" -> accounts.filter { it.root == "Assets" && it.row != "A_ACCUM_DEP" }
            else -> emptyList()
        }.map { PickerAccount(it.account, it.name, cleanDisplayName(it.name), it.row, it.balance) }

        val base = fromDb.ifEmpty {
            when (selectedType.code) {
                "income" -> FALLBACK_INCOME
                "debt_repay" -> listOf(
                    PickerAccount("Liabilities:CreditCard:CMB", "信用卡应付账款", "信用卡应付账款", "L_CC"),
                    PickerAccount("Liabilities:ShortTerm:Meituan", "美团月付/账单", "美团月付/账单", "L_PAYABLE"),
                    PickerAccount("Liabilities:ShortTerm:CMBInstallment", "招行分期", "招行分期", "L_PAYABLE"),
                    PickerAccount("Liabilities:ShortTerm:EZhaoDai", "e招贷", "e招贷", "L_SHORT_DEBT")
                )
                "transfer" -> FALLBACK_PAY
                else -> FALLBACK_EXPENSE
            }
        }
        if (selectedType.code in setOf("transfer", "debt_repay")) applyOrder(base) else base
    }

    var selectedPay by remember { mutableStateOf(payOptions.firstOrNull()?.account ?: "Assets:Cash:WeChat") }
    var selectedCat by remember { mutableStateOf(categoryOptions.firstOrNull()?.account ?: "Expenses:Living:Food") }
    var hasManualPayPick by remember { mutableStateOf(false) }

    LaunchedEffect(payOptions) {
        if (payOptions.isNotEmpty() && (!hasManualPayPick || payOptions.none { it.account == selectedPay })) {
            selectedPay = payOptions.first().account
        }
    }
    LaunchedEffect(categoryOptions) {
        if (categoryOptions.isNotEmpty() && categoryOptions.none { it.account == selectedCat }) {
            selectedCat = categoryOptions.first().account
        }
    }

    val activePayObj = payOptions.firstOrNull { it.account == selectedPay } ?: payOptions.first()
    val activeCatObj = categoryOptions.firstOrNull { it.account == selectedCat } ?: categoryOptions.first()
    val evaluated = remember(expr) { evalSimpleExpr(expr) }
    val canSubmit = evaluated != null && abs(evaluated) >= 0.01 &&
        (!selectedType.needsCategory || selectedType.code != "transfer" || selectedCat != selectedPay)

    val amountColor = when {
        selectedType.code == "income" || selectedType.code == "reimburse_get" -> palette.positive
        selectedType.allowNegative && (evaluated ?: 0.0) >= 0 -> palette.positive
        selectedType.allowNegative && (evaluated ?: 0.0) < 0 -> palette.negative
        selectedType.code == "expense" -> palette.ink
        else -> palette.accent
    }

    val segKey = if (PRIMARY_TYPES.any { it.code == selectedType.code }) selectedType.code else "MORE"
    val segItems = listOf(
        "expense" to "支出",
        "income" to "收入",
        "transfer" to "转账",
        "MORE" to if (segKey == "MORE") (if (plainTerm) selectedType.plainLabel else selectedType.stdLabel) else "更多"
    )

    val catRoleLabel = when (selectedType.code) {
        "income" -> "收入"
        "transfer" -> "转入"
        "debt_repay" -> "负债"
        else -> "分类"
    }
    val payRoleLabel = when (selectedType.code) {
        "income", "reimburse_get" -> "收款"
        "transfer", "debt_repay" -> "转出"
        else -> "账户"
    }

    // --- Modal Bottom Sheets (Full-width iOS Grouped Lists, Zero Truncation) ---
    if (showMoreTypesSheet) {
        ModalBottomSheet(
            onDismissRequest = { showMoreTypesSheet = false },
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
                Text("专项复式记账", style = MaterialTheme.typography.titleMedium, color = palette.ink, modifier = Modifier.padding(start = 6.dp))
                AppleCard(cornerRadius = 18.dp, padding = 0.dp) {
                    MORE_TYPES.forEachIndexed { idx, spec ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedType = spec
                                    if (!spec.allowNegative && expr.startsWith("-")) expr = expr.removePrefix("-")
                                    showMoreTypesSheet = false
                                }
                                .padding(horizontal = 16.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            AppleIconBadge(spec.icon, spec.badgeColor, size = 34.dp, cornerRadius = 9.dp)
                            Text(
                                text = if (plainTerm) spec.plainLabel else spec.stdLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = palette.ink,
                                modifier = Modifier.weight(1f)
                            )
                            if (selectedType.code == spec.code) {
                                Icon(Icons.Rounded.Check, contentDescription = null, tint = palette.accent, modifier = Modifier.size(20.dp))
                            }
                        }
                        if (idx != MORE_TYPES.lastIndex) {
                            HorizontalDivider(modifier = Modifier.padding(start = 62.dp), thickness = 0.5.dp, color = palette.border)
                        }
                    }
                }
            }
        }
    }

    if (showCategorySheet && selectedType.needsCategory) {
        val sheetTitle = when (selectedType.code) {
            "income" -> "选择收入科目"
            "transfer" -> "选择转入账户"
            "debt_repay" -> "选择还款负债"
            else -> if (plainTerm) "选择消费分类" else "选择费用科目"
        }
        val showBalances = selectedType.code in setOf("transfer", "debt_repay")
        ModalBottomSheet(
            onDismissRequest = { showCategorySheet = false },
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
                Text(sheetTitle, style = MaterialTheme.typography.titleMedium, color = palette.ink, modifier = Modifier.padding(start = 6.dp))
                AppleCard(cornerRadius = 18.dp, padding = 0.dp) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 440.dp)
                    ) {
                        itemsIndexed(categoryOptions, key = { _, it -> it.account }) { idx, opt ->
                            val active = opt.account == selectedCat
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(if (active) palette.accentSoft.copy(alpha = 0.55f) else Color.Transparent)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        selectedCat = opt.account
                                        showCategorySheet = false
                                    }
                                    .padding(horizontal = 16.dp, vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                AccountBadge(
                                    account = opt.account,
                                    name = opt.name,
                                    row = opt.row,
                                    size = 34.dp,
                                    cornerRadius = 9.dp
                                )
                                Text(
                                    text = opt.cleanName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontSize = 15.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (active) palette.accent else palette.ink,
                                    modifier = Modifier.weight(1f)
                                )
                                if (showBalances) {
                                    opt.balance?.let { bal ->
                                        Text(
                                            text = MoneyFmt.amount(bal, masked),
                                            style = TextStyle(
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.Medium,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            color = palette.ink2
                                        )
                                    }
                                }
                                if (active) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, tint = palette.accent, modifier = Modifier.size(20.dp))
                                }
                            }
                            if (idx != categoryOptions.lastIndex) {
                                HorizontalDivider(modifier = Modifier.padding(start = 62.dp), thickness = 0.5.dp, color = palette.border)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAccountSheet && selectedType.needsPayAccount) {
        val sheetTitle = when (selectedType.code) {
            "income", "reimburse_get" -> "选择收款账户"
            "transfer", "debt_repay" -> "选择转出账户"
            else -> "选择支付账户"
        }
        ModalBottomSheet(
            onDismissRequest = {
                showAccountSheet = false
                reorderAccountsMode = false
            },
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
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (reorderAccountsMode) "调整默认账户顺序" else sheetTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.ink
                    )
                    TextButton(onClick = { reorderAccountsMode = !reorderAccountsMode }) {
                        Text(if (reorderAccountsMode) "完成" else "排序", fontWeight = FontWeight.SemiBold)
                    }
                }
                AppleCard(cornerRadius = 18.dp, padding = 0.dp) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 440.dp)
                    ) {
                        itemsIndexed(payOptions, key = { _, it -> it.account }) { idx, opt ->
                            val active = opt.account == selectedPay
                            fun commitOrder(newList: List<String>) {
                                val merged = (newList + accountOrder).distinct()
                                onUpdateAccountOrder(merged)
                                if (newList.isNotEmpty()) {
                                    hasManualPayPick = false
                                    selectedPay = newList.first()
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(if (!reorderAccountsMode && active) palette.accentSoft.copy(alpha = 0.55f) else Color.Transparent)
                                    .clickable(enabled = !reorderAccountsMode) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        hasManualPayPick = true
                                        selectedPay = opt.account
                                        showAccountSheet = false
                                    }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                AccountBadge(
                                    account = opt.account,
                                    name = opt.name,
                                    row = opt.row,
                                    size = 34.dp,
                                    cornerRadius = 9.dp
                                )
                                Text(
                                    text = opt.cleanName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontSize = 15.sp,
                                    fontWeight = if (!reorderAccountsMode && active) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (!reorderAccountsMode && active) palette.accent else palette.ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (reorderAccountsMode) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                        if (idx > 0) {
                                            Box(
                                                modifier = Modifier
                                                    .size(30.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(palette.canvas)
                                                    .clickable {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        val cur = payOptions.map { it.account }.toMutableList()
                                                        val moved = cur.removeAt(idx)
                                                        cur.add(0, moved)
                                                        commitOrder(cur)
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(Icons.Rounded.VerticalAlignTop, contentDescription = "置顶默认", tint = palette.accent, modifier = Modifier.size(16.dp))
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .size(30.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(palette.canvas)
                                                    .clickable {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        val cur = payOptions.map { it.account }.toMutableList()
                                                        val moved = cur.removeAt(idx)
                                                        cur.add(idx - 1, moved)
                                                        commitOrder(cur)
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "上移", tint = palette.ink2, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                        if (idx < payOptions.lastIndex) {
                                            Box(
                                                modifier = Modifier
                                                    .size(30.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(palette.canvas)
                                                    .clickable {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        val cur = payOptions.map { it.account }.toMutableList()
                                                        val moved = cur.removeAt(idx)
                                                        cur.add(idx + 1, moved)
                                                        commitOrder(cur)
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "下移", tint = palette.ink2, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                } else {
                                    opt.balance?.let { bal ->
                                        Text(
                                            text = MoneyFmt.amount(bal, masked),
                                            style = TextStyle(
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.Medium,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            color = palette.ink2
                                        )
                                    }
                                    if (active) {
                                        Icon(Icons.Rounded.Check, contentDescription = null, tint = palette.accent, modifier = Modifier.size(20.dp))
                                    }
                                }
                            }
                            if (idx != payOptions.lastIndex) {
                                HorizontalDivider(modifier = Modifier.padding(start = 62.dp), thickness = 0.5.dp, color = palette.border)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showMemoSheet) {
        ModalBottomSheet(
            onDismissRequest = { showMemoSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = palette.canvas
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("商户与备注", style = MaterialTheme.typography.titleMedium, color = palette.ink)
                OutlinedTextField(
                    value = payee,
                    onValueChange = { payee = it },
                    label = { Text("商户 / 交易对象") },
                    placeholder = { Text("例如：瑞幸咖啡、美团、公司") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )
                OutlinedTextField(
                    value = memo,
                    onValueChange = { memo = it },
                    label = { Text("备注说明") },
                    placeholder = { Text("例如：冰美式、12月房租") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )
                Button(
                    onClick = { showMemoSheet = false },
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("完成", fontWeight = FontWeight.SemiBold)
                }
            }
        }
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
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("取消") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    // --- Main Apple Cash-Style Layout (Full-Width Readable Rows + Tactile Keypad) ---
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas)
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(4.dp))

        // 1. Clean 4-Segment iOS Control
        AppleSegmentedBar(
            items = segItems,
            selectedKey = segKey,
            onSelect = { key ->
                if (key == "MORE") {
                    showMoreTypesSheet = true
                } else {
                    val found = PRIMARY_TYPES.firstOrNull { it.code == key } ?: PRIMARY_TYPES[0]
                    selectedType = found
                    if (!found.allowNegative && expr.startsWith("-")) expr = expr.removePrefix("-")
                }
            }
        )

        // 2. Breathable Center Amount Stage
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (selectedType.allowNegative) {
                Text(
                    text = "可按 +/- 切换盈亏方向",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.ink2
                )
                Spacer(Modifier.height(6.dp))
            }

            val displayFontSize = when {
                expr.length > 12 -> 32.sp
                expr.length > 8 -> 40.sp
                else -> 48.sp
            }
            Text(
                text = if (expr.isBlank()) "¥0.00" else "¥$expr",
                style = TextStyle(
                    fontSize = displayFontSize,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-1.4).sp,
                    fontFeatureSettings = "tnum"
                ),
                color = amountColor,
                maxLines = 1,
                textAlign = TextAlign.Center
            )

            if (expr.contains("+") || expr.drop(1).contains("-")) {
                evaluated?.let { v ->
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "= ¥${String.format(Locale.US, "%.2f", v)}",
                        style = TextStyle(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            fontFeatureSettings = "tnum"
                        ),
                        color = palette.ink2
                    )
                }
            }
        }

        // 3. Full-Width Apple Grouped Form Card (100% readable full names, zero truncation!)
        AppleCard(cornerRadius = 18.dp, padding = 0.dp) {
            if (selectedType.needsCategory) {
                RecordFormRow(
                    role = catRoleLabel,
                    account = activeCatObj.account,
                    name = activeCatObj.name,
                    row = activeCatObj.row,
                    displayValue = activeCatObj.cleanName,
                    onClick = { showCategorySheet = true }
                )
                HorizontalDivider(modifier = Modifier.padding(start = 58.dp), thickness = 0.5.dp, color = palette.border)
            }
            if (selectedType.needsPayAccount) {
                RecordFormRow(
                    role = payRoleLabel,
                    account = activePayObj.account,
                    name = activePayObj.name,
                    row = activePayObj.row,
                    displayValue = activePayObj.cleanName,
                    onClick = { showAccountSheet = true }
                )
                HorizontalDivider(modifier = Modifier.padding(start = 58.dp), thickness = 0.5.dp, color = palette.border)
            }

            // Compact inline Date + Note row
            val today = LocalDate.now()
            val dateLabel = when (date) {
                today -> "今天 · ${date.monthValue}/${date.dayOfMonth}"
                today.minusDays(1) -> "昨天 · ${date.monthValue}/${date.dayOfMonth}"
                else -> date.toString()
            }
            val notePreview = listOf(payee.trim(), memo.trim()).filter { it.isNotEmpty() }.joinToString(" · ")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(0.95f)
                        .fillMaxSize()
                        .clickable { showDatePicker = true }
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CalendarToday,
                        contentDescription = null,
                        tint = if (date != today) palette.accent else palette.ink2,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = dateLabel,
                        style = TextStyle(fontSize = 13.5.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"),
                        color = if (date != today) palette.accent else palette.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box(modifier = Modifier.width(0.5.dp).height(20.dp).background(palette.border))

                Row(
                    modifier = Modifier
                        .weight(1.35f)
                        .fillMaxSize()
                        .clickable { showMemoSheet = true }
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = null,
                        tint = if (notePreview.isNotEmpty()) palette.accent else palette.ink2,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = notePreview.ifEmpty { "商户 / 备注" },
                        fontSize = 13.5.sp,
                        fontWeight = if (notePreview.isNotEmpty()) FontWeight.Medium else FontWeight.Normal,
                        color = if (notePreview.isNotEmpty()) palette.ink else palette.ink2,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // 4. Tactile Haptic Apple Numeric Keypad
        AppleHapticKeypad(
            allowNegativePrefix = selectedType.allowNegative,
            canSubmit = canSubmit,
            onKey = { key ->
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                expr = applyKeypadInput(expr, key, selectedType.allowNegative)
            },
            onSubmit = {
                val finalAmt = evaluated ?: return@AppleHapticKeypad
                val normalized = if (selectedType.allowNegative) finalAmt else abs(finalAmt)
                if (abs(normalized) < 0.01) return@AppleHapticKeypad
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onSave(
                    date.toString(),
                    selectedType.code,
                    payee,
                    memo,
                    normalized,
                    if (selectedType.needsCategory) selectedCat else "",
                    if (selectedType.needsPayAccount) selectedPay else ""
                ) {
                    expr = ""
                    payee = ""
                    memo = ""
                }
            }
        )

        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun RecordFormRow(
    role: String,
    account: String,
    name: String,
    row: String,
    displayValue: String,
    onClick: () -> Unit
) {
    val palette = LocalP10kPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        AccountBadge(
            account = account,
            name = name,
            row = row,
            size = 32.dp,
            cornerRadius = 9.dp
        )
        Text(
            text = role,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Medium,
            color = palette.ink2
        )
        Text(
            text = displayValue,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.ink,
            textAlign = TextAlign.End,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = palette.ink3,
            modifier = Modifier.size(19.dp)
        )
    }
}

@Composable
private fun AppleHapticKeypad(
    allowNegativePrefix: Boolean,
    canSubmit: Boolean,
    onKey: (String) -> Unit,
    onSubmit: () -> Unit
) {
    val palette = LocalP10kPalette.current
    val rows = listOf(
        listOf("1", "2", "3", "DEL"),
        listOf("4", "5", "6", "+"),
        listOf("7", "8", "9", "-"),
        listOf(if (allowNegativePrefix) "+/-" else "C", "0", ".", "OK")
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                row.forEach { key ->
                    val isOk = key == "OK"
                    val isOp = key in setOf("DEL", "+", "-", "C", "+/-")
                    val shape = RoundedCornerShape(15.dp)
                    val bg = when {
                        isOk && canSubmit -> palette.accent
                        isOk -> if (palette.isDark) Color(0xFF2C2C2E) else Color(0xFFDCDCE0)
                        isOp -> if (palette.isDark) Color(0xFF2C2C2E) else Color(0xFFE5E5EA)
                        else -> palette.surface
                    }
                    val fg = when {
                        isOk && canSubmit -> Color.White
                        isOk -> palette.ink3
                        isOp -> palette.ink2
                        else -> palette.ink
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .then(
                                if (!palette.isDark && (!isOp || (isOk && canSubmit))) {
                                    Modifier.shadow(1.5.dp, shape, spotColor = Color.Black.copy(alpha = 0.08f))
                                } else Modifier
                            )
                            .clip(shape)
                            .background(bg)
                            .clickable(
                                enabled = !isOk || canSubmit,
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                if (isOk) onSubmit() else onKey(key)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        when (key) {
                            "DEL" -> Icon(Icons.AutoMirrored.Rounded.Backspace, contentDescription = "退格", tint = fg, modifier = Modifier.size(20.dp))
                            "OK" -> Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Rounded.Check, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
                                Text("记账", color = fg, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            }
                            else -> Text(
                                text = key,
                                style = TextStyle(
                                    fontSize = if (isOp) 17.sp else 21.sp,
                                    fontWeight = FontWeight.Medium,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = fg
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun cleanDisplayName(raw: String): String {
    return raw.substringBefore("（").substringBefore("(").trim().ifEmpty { raw }
}

private fun applyKeypadInput(cur: String, key: String, allowNegative: Boolean): String {
    if (key == "C") return ""
    if (key == "DEL") return if (cur.isNotEmpty()) cur.dropLast(1) else ""
    if (key == "+/-") {
        if (!allowNegative) return cur
        return if (cur.startsWith("-")) cur.removePrefix("-") else if (cur.isEmpty()) "-" else "-$cur"
    }
    if (cur.length >= 16) return cur
    if (key == "+" || key == "-") {
        if (cur.isEmpty()) return if (key == "-" && allowNegative) "-" else ""
        if (cur.last() == '+' || cur.last() == '-') return cur.dropLast(1) + key
        return cur + key
    }
    if (key == ".") {
        val lastToken = cur.split('+', '-').lastOrNull().orEmpty()
        if (lastToken.contains(".")) return cur
        return if (lastToken.isEmpty()) "${cur}0." else "$cur."
    }
    val lastToken = cur.split('+', '-').lastOrNull().orEmpty()
    val dotIdx = lastToken.indexOf('.')
    if (dotIdx >= 0 && lastToken.length - dotIdx > 2) return cur
    return cur + key
}

private fun evalSimpleExpr(raw: String): Double? {
    val s = raw.trim()
    if (s.isEmpty() || s == "-" || s == "+") return null
    var sum = 0.0
    var sign = 1.0
    var i = 0
    var hasNumber = false
    while (i < s.length) {
        when (s[i]) {
            '+' -> { sign = 1.0; i++ }
            '-' -> { sign = -1.0; i++ }
            else -> {
                val start = i
                while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
                if (i == start) return null
                val num = s.substring(start, i).toDoubleOrNull() ?: return null
                sum += sign * num
                hasNumber = true
            }
        }
    }
    if (!hasNumber) return null
    return (sum * 100.0).roundToLong() / 100.0
}
