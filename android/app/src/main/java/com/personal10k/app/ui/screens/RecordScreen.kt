package com.personal10k.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal10k.app.data.local.AccountCacheEntity
import com.personal10k.app.ui.theme.AppleCard
import com.personal10k.app.ui.theme.LocalP10kPalette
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
    val needsCategory: Boolean = true,
    val needsPayAccount: Boolean = true,
    val allowNegative: Boolean = false
)

private val TX_TYPES = listOf(
    TxTypeSpec("expense", "费用支出", "支出"),
    TxTypeSpec("income", "收入入账", "收入"),
    TxTypeSpec("transfer", "资产划转", "转账"),
    TxTypeSpec("debt_repay", "偿还负债", "还债"),
    TxTypeSpec("reimburse_pay", "应收垫付", "报销垫付", needsCategory = false),
    TxTypeSpec("reimburse_get", "应收回款", "报销回款", needsCategory = false),
    TxTypeSpec("mtm_stock", "股票 OCI", "股票估值", needsCategory = false, needsPayAccount = false, allowNegative = true),
    TxTypeSpec("mtm_ins", "保单 OCI", "保单估值", needsCategory = false, needsPayAccount = false, allowNegative = true)
)

private data class AccountOption(val account: String, val label: String)

private val FALLBACK_PAY_ACCOUNTS = listOf(
    AccountOption("Assets:Cash:WeChat", "微信零钱"),
    AccountOption("Assets:Cash:CMB:ZhaoZhaoBao", "招行朝朝宝"),
    AccountOption("Assets:Cash:CMB", "招商银行活期"),
    AccountOption("Liabilities:CreditCard:CMB", "招行信用卡"),
    AccountOption("Liabilities:ShortTerm:Meituan", "美团月付"),
    AccountOption("Assets:Cash:Alipay", "支付宝余额")
)

private val FALLBACK_EXPENSE_ACCOUNTS = listOf(
    AccountOption("Expenses:Living:Food", "饮食生鲜"),
    AccountOption("Expenses:Living:Transport", "通勤交通"),
    AccountOption("Expenses:Living:Housing", "租房水电"),
    AccountOption("Expenses:Living:Health", "医疗健康"),
    AccountOption("Expenses:OpEx:Growth", "学习与AI订阅"),
    AccountOption("Expenses:OpEx:Lifestyle", "购物社交"),
    AccountOption("Expenses:OpEx:Travel", "旅行度假")
)

private val FALLBACK_INCOME_ACCOUNTS = listOf(
    AccountOption("Income:Salary", "工资薪金"),
    AccountOption("Income:Bonus", "年终奖绩效"),
    AccountOption("Income:Investment:Dividend", "利息与股息"),
    AccountOption("Income:Side", "副业其他")
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordScreen(
    accounts: List<AccountCacheEntity>,
    plainTerm: Boolean,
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

    var selectedType by remember { mutableStateOf(TX_TYPES[0]) }
    var date by remember { mutableStateOf(LocalDate.now()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var expr by remember { mutableStateOf("") }
    var payee by remember { mutableStateOf("") }
    var memo by remember { mutableStateOf("") }

    val payOptions = remember(accounts, selectedType.code) {
        val fromDb = when (selectedType.code) {
            "expense", "reimburse_pay" -> accounts.filter {
                it.row in setOf("A_CASH", "A_MMF", "L_CC", "L_PAYABLE")
            }
            "income", "reimburse_get", "debt_repay", "transfer" -> accounts.filter {
                it.row in setOf("A_CASH", "A_MMF", "A_SHORT_INV", "A_EQUITY")
            }
            else -> emptyList()
        }.map { AccountOption(it.account, shortName(it.name)) }
        fromDb.ifEmpty { FALLBACK_PAY_ACCOUNTS }
    }

    val categoryOptions = remember(accounts, selectedType.code) {
        val fromDb = when (selectedType.code) {
            "expense" -> accounts.filter { it.root == "Expenses" && it.row != "X_DEP" }
            "income" -> accounts.filter { it.root == "Income" }
            "debt_repay" -> accounts.filter { it.root == "Liabilities" }
            "transfer" -> accounts.filter { it.root == "Assets" && it.row != "A_ACCUM_DEP" }
            else -> emptyList()
        }.map { AccountOption(it.account, shortName(it.name)) }

        fromDb.ifEmpty {
            when (selectedType.code) {
                "income" -> FALLBACK_INCOME_ACCOUNTS
                "debt_repay" -> listOf(
                    AccountOption("Liabilities:CreditCard:CMB", "招行信用卡"),
                    AccountOption("Liabilities:ShortTerm:Meituan", "美团月付"),
                    AccountOption("Liabilities:ShortTerm:CMBInstallment", "招行分期"),
                    AccountOption("Liabilities:ShortTerm:EZhaoDai", "e招贷")
                )
                "transfer" -> FALLBACK_PAY_ACCOUNTS
                else -> FALLBACK_EXPENSE_ACCOUNTS
            }
        }
    }

    var selectedPay by remember { mutableStateOf(payOptions.firstOrNull()?.account ?: "Assets:Cash:WeChat") }
    var selectedCat by remember { mutableStateOf(categoryOptions.firstOrNull()?.account ?: "Expenses:Living:Food") }

    LaunchedEffect(payOptions) {
        if (payOptions.isNotEmpty() && payOptions.none { it.account == selectedPay }) {
            selectedPay = payOptions.first().account
        }
    }
    LaunchedEffect(categoryOptions) {
        if (categoryOptions.isNotEmpty() && categoryOptions.none { it.account == selectedCat }) {
            selectedCat = categoryOptions.first().account
        }
    }

    val evaluated = remember(expr) { evalSimpleExpr(expr) }
    val amountColor = when {
        selectedType.code == "income" || selectedType.code == "reimburse_get" -> palette.positive
        selectedType.allowNegative && (evaluated ?: 0.0) >= 0 -> palette.positive
        selectedType.allowNegative && (evaluated ?: 0.0) < 0 -> palette.negative
        selectedType.code == "expense" -> palette.ink
        else -> palette.accent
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas)
            .padding(horizontal = 16.dp)
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Spacer(Modifier.height(6.dp))

            // iOS Pill Strip for Entry Type
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TX_TYPES.forEach { spec ->
                    val active = spec.code == selectedType.code
                    val pillShape = RoundedCornerShape(20.dp)
                    Box(
                        modifier = Modifier
                            .then(
                                if (active && !palette.isDark) {
                                    Modifier.shadow(2.dp, pillShape, spotColor = palette.accent.copy(alpha = 0.28f))
                                } else Modifier
                            )
                            .clip(pillShape)
                            .background(if (active) palette.accent else palette.surface)
                            .clickable {
                                selectedType = spec
                                if (!spec.allowNegative && expr.startsWith("-")) {
                                    expr = expr.removePrefix("-")
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = if (plainTerm) spec.plainLabel else spec.stdLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (active) Color.White else palette.ink2,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                        )
                    }
                }
            }

            // Apple Wallet-style Amount Hero Card
            AppleCard(cornerRadius = 22.dp, padding = 18.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (selectedType.allowNegative) "本期估值变动（正浮盈 / 负浮亏）" else "金额 (CNY)",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.ink3
                    )
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(palette.canvas)
                            .clickable { showDatePicker = true }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            Icons.Rounded.CalendarToday,
                            contentDescription = "选择日期",
                            tint = palette.accent,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = date.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.ink
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (expr.isBlank()) "¥ 0.00" else "¥ $expr",
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.8).sp,
                        fontFamily = FontFamily.Monospace,
                        color = amountColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (expr.contains("+") || expr.drop(1).contains("-")) {
                        evaluated?.let { v ->
                            Text(
                                text = "= ${String.format(Locale.US, "%.2f", v)}",
                                style = MaterialTheme.typography.labelMedium,
                                fontFamily = FontFamily.Monospace,
                                color = palette.ink3
                            )
                        }
                    }
                }
            }

            // Inset Grouped Card for Accounts & Payee/Memo
            AppleCard(cornerRadius = 20.dp, padding = 16.dp) {
                if (selectedType.needsPayAccount) {
                    val payLabel = when (selectedType.code) {
                        "income", "reimburse_get" -> "收款账户"
                        "transfer", "debt_repay" -> "转出 / 付款账户"
                        else -> "支付账户"
                    }
                    AccountPillGroup(
                        title = payLabel,
                        options = payOptions,
                        selectedAccount = selectedPay,
                        onSelect = { selectedPay = it }
                    )
                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider(thickness = 0.5.dp, color = palette.border)
                    Spacer(Modifier.height(12.dp))
                }

                if (selectedType.needsCategory) {
                    val catLabel = when (selectedType.code) {
                        "income" -> "收入科目"
                        "transfer" -> "转入账户"
                        "debt_repay" -> "还款目标负债"
                        else -> if (plainTerm) "花在哪里" else "费用科目"
                    }
                    AccountPillGroup(
                        title = catLabel,
                        options = categoryOptions,
                        selectedAccount = selectedCat,
                        onSelect = { selectedCat = it }
                    )
                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider(thickness = 0.5.dp, color = palette.border)
                    Spacer(Modifier.height(12.dp))
                }

                // Clean iOS-style inline fields (no bulky Material boxes)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AppleInlineInput(
                        value = payee,
                        onValueChange = { payee = it },
                        placeholder = "商户 / 对象",
                        modifier = Modifier.weight(1f)
                    )
                    AppleInlineInput(
                        value = memo,
                        onValueChange = { memo = it },
                        placeholder = "备注（可选）",
                        modifier = Modifier.weight(1.25f)
                    )
                }
            }

            Spacer(Modifier.height(2.dp))
        }

        // Apple Calculator-Inspired Tactile Keypad
        AppleNumericKeypad(
            allowNegativePrefix = selectedType.allowNegative,
            canSubmit = evaluated != null && abs(evaluated) >= 0.01 &&
                (!selectedType.needsCategory || selectedType.code != "transfer" || selectedCat != selectedPay),
            onKey = { key ->
                expr = applyKeypadInput(expr, key, selectedType.allowNegative)
            },
            onSubmit = {
                val finalAmt = evaluated ?: return@AppleNumericKeypad
                val normalized = if (selectedType.allowNegative) finalAmt else abs(finalAmt)
                if (abs(normalized) < 0.01) return@AppleNumericKeypad
                onSave(
                    date.toString(),
                    selectedType.code,
                    payee,
                    memo,
                    (normalized * 100.0).roundToLong() / 100.0,
                    selectedCat,
                    selectedPay
                ) {
                    expr = ""
                    payee = ""
                    memo = ""
                }
            }
        )
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun AppleInlineInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalP10kPalette.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(palette.canvas)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        if (value.isEmpty()) {
            Text(placeholder, style = MaterialTheme.typography.bodySmall, color = palette.ink3)
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(color = palette.ink, fontSize = 14.sp),
            cursorBrush = SolidColor(palette.accent),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun AccountPillGroup(
    title: String,
    options: List<AccountOption>,
    selectedAccount: String,
    onSelect: (String) -> Unit
) {
    val palette = LocalP10kPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text = title, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, color = palette.ink2)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            options.forEach { opt ->
                val active = opt.account == selectedAccount
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (active) palette.accentSoft else palette.canvas)
                        .clickable { onSelect(opt.account) }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = opt.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (active) palette.accent else palette.ink,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                    )
                }
            }
        }
    }
}

@Composable
private fun AppleNumericKeypad(
    allowNegativePrefix: Boolean,
    canSubmit: Boolean,
    onKey: (String) -> Unit,
    onSubmit: () -> Unit
) {
    val palette = LocalP10kPalette.current
    val rows = listOf(
        listOf("7", "8", "9", "DEL"),
        listOf("4", "5", "6", "+"),
        listOf("1", "2", "3", "-"),
        listOf(if (allowNegativePrefix) "+/-" else "C", "0", ".", "OK")
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                row.forEach { key ->
                    val isOk = key == "OK"
                    val isOp = key in setOf("DEL", "+", "-", "C", "+/-")
                    val shape = RoundedCornerShape(14.dp)
                    val bg = when {
                        isOk && canSubmit -> palette.accent
                        isOk -> palette.well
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
                            .height(48.dp)
                            .then(
                                if (!palette.isDark && (!isOp || (isOk && canSubmit))) {
                                    Modifier.shadow(1.5.dp, shape, spotColor = Color.Black.copy(alpha = 0.08f))
                                } else Modifier
                            )
                            .clip(shape)
                            .background(bg)
                            .clickable(enabled = !isOk || canSubmit) {
                                if (isOk) onSubmit() else onKey(key)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        when (key) {
                            "DEL" -> Icon(
                                Icons.AutoMirrored.Rounded.Backspace,
                                contentDescription = "退格",
                                tint = fg,
                                modifier = Modifier.size(19.dp)
                            )
                            "OK" -> Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Rounded.Check, contentDescription = null, tint = fg, modifier = Modifier.size(17.dp))
                                Text("完成", color = fg, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            }
                            else -> Text(
                                text = key,
                                color = fg,
                                fontSize = if (isOp) 16.sp else 19.sp,
                                fontWeight = FontWeight.Medium,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun shortName(raw: String): String {
    return raw.substringBefore("（").substringBefore("(").trim().ifEmpty { raw }
}

private fun applyKeypadInput(cur: String, key: String, allowNegative: Boolean): String {
    if (key == "C") return ""
    if (key == "DEL") return if (cur.isNotEmpty()) cur.dropLast(1) else ""
    if (key == "+/-") {
        if (!allowNegative) return cur
        return if (cur.startsWith("-")) cur.removePrefix("-") else if (cur.isEmpty()) "-" else "-$cur"
    }
    if (cur.length >= 18) return cur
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
    return if (hasNumber) sum else null
}
