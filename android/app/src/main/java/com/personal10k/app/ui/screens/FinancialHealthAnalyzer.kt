package com.personal10k.app.ui.screens

import androidx.compose.ui.graphics.Color
import com.personal10k.app.data.remote.MobileSnapshotDto
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

enum class HealthLevel {
    GOOD, WARN, RISK, NEUTRAL
}

data class HealthMetricItem(
    val title: String,
    val valueText: String,
    val ratio01: Float,
    val badge: String,
    val level: HealthLevel
)

data class AssetAllocationSlice(
    val label: String,
    val amount: Double,
    val pct: Float,
    val color: Color
)

data class FinancialHealthReport(
    val score: Int,
    val grade: String,
    val level: HealthLevel,
    val metrics: List<HealthMetricItem>,
    val allocations: List<AssetAllocationSlice>,
    val alerts: List<String>
)

/**
 * 100% deterministic, offline-capable static financial health analyzer
 * powered strictly by real Beancount/rustledger balance sheet & cashflow KPIs.
 */
object FinancialHealthAnalyzer {

    fun analyze(snapshot: MobileSnapshotDto, plainTerm: Boolean): FinancialHealthReport {
        fun t(std: String, plain: String) = if (plainTerm) plain else std

        val k = snapshot.kpis
        val d = snapshot.diagram
        val totalAssets = k.totalAssets.coerceAtLeast(0.0)
        val totalLiab = k.totalLiab.coerceAtLeast(0.0)
        val currAssets = k.currAssets.coerceAtLeast(0.0)
        val currLiab = k.currLiab.coerceAtLeast(0.0)
        val liquidNet = k.liquidNetFinancial

        val alerts = mutableListOf<String>()
        var earnedPoints = 0.0
        var maxPoints = 0.0

        // 1. Debt-to-Asset Ratio (weight 30)
        val debtRatio = if (totalAssets > 0.01) (totalLiab / totalAssets).coerceAtLeast(0.0) else 0.0
        val (debtPts, debtLevel, debtBadge) = when {
            debtRatio <= 0.30 -> Triple(30.0, HealthLevel.GOOD, "稳健")
            debtRatio <= 0.50 -> Triple(20.0, HealthLevel.WARN, "适中")
            else -> {
                alerts.add("${t("资产负债率", "欠款比例")} ${pctStr(debtRatio)}，杠杆偏高")
                Triple(8.0, HealthLevel.RISK, "偏高")
            }
        }
        earnedPoints += debtPts
        maxPoints += 30.0
        val debtMetric = HealthMetricItem(
            title = t("资产负债率", "欠款比例"),
            valueText = pctStr(debtRatio),
            ratio01 = (debtRatio.toFloat() / 0.8f).coerceIn(0f, 1f),
            badge = debtBadge,
            level = debtLevel
        )

        // 2. Current / Short-Term Debt Coverage Ratio (weight 25)
        val hasShortDebt = currLiab >= 0.01
        val currentRatio = if (hasShortDebt) currAssets / currLiab else null
        val (crPts, crLevel, crBadge, crText, crBar) = when {
            !hasShortDebt -> Quint(25.0, HealthLevel.GOOD, "无短债", "无短债", 1f)
            currentRatio!! >= 2.0 -> Quint(25.0, HealthLevel.GOOD, "充裕", String.format(Locale.US, "%.1fx", currentRatio), (currentRatio.toFloat() / 4f).coerceIn(0.15f, 1f))
            currentRatio >= 1.2 -> Quint(17.0, HealthLevel.WARN, "尚可", String.format(Locale.US, "%.1fx", currentRatio), (currentRatio.toFloat() / 4f).coerceIn(0.15f, 1f))
            else -> {
                alerts.add("${t("流动比率", "短债覆盖")}仅 ${String.format(Locale.US, "%.1f", currentRatio)} 倍，短期偿债承压")
                Quint(7.0, HealthLevel.RISK, "吃紧", String.format(Locale.US, "%.1fx", currentRatio), (currentRatio.toFloat() / 4f).coerceIn(0.08f, 1f))
            }
        }
        earnedPoints += crPts
        maxPoints += 25.0
        val currentMetric = HealthMetricItem(
            title = t("流动比率", "短债覆盖"),
            valueText = crText,
            ratio01 = crBar,
            badge = crBadge,
            level = crLevel
        )

        // 3. Liquid Net Financial Cushion (weight 25)
        val liquidRatio = if (totalAssets > 0.01) liquidNet / totalAssets else 0.0
        val (liqPts, liqLevel, liqBadge) = when {
            liquidNet < 0 -> {
                alerts.add("${t("净流动资金", "流动净额")}为负，流动金融资产不足以覆盖短期负债")
                Triple(4.0, HealthLevel.RISK, "透支")
            }
            liquidRatio >= 0.15 -> Triple(25.0, HealthLevel.GOOD, "充裕")
            liquidRatio >= 0.06 -> Triple(17.0, HealthLevel.WARN, "偏薄")
            else -> {
                alerts.add("${t("净流动资金", "流动净额")}占比仅 ${pctStr(liquidRatio)}，应急缓冲偏薄")
                Triple(9.0, HealthLevel.RISK, "偏低")
            }
        }
        earnedPoints += liqPts
        maxPoints += 25.0
        val liquidMetric = HealthMetricItem(
            title = t("净流动占比", "流动净额占比"),
            valueText = pctStr(liquidRatio),
            ratio01 = (liquidRatio.toFloat().coerceAtLeast(0f) / 0.5f).coerceIn(0f, 1f),
            badge = liqBadge,
            level = liqLevel
        )

        // 4. Period Savings Rate (weight 20, skipped from denominator if no period revenue)
        val periodRev = (d.opRev + d.finRev).takeIf { it >= 1.0 } ?: k.ytdIncome.takeIf { it >= 1.0 } ?: 0.0
        val periodNi = if ((d.opRev + d.finRev) >= 1.0) d.netIncome else k.ytdNetIncome
        val savingsMetric = if (periodRev >= 1.0) {
            val sr = periodNi / periodRev
            val (srPts, srLevel, srBadge) = when {
                sr >= 0.30 -> Triple(20.0, HealthLevel.GOOD, "优秀")
                sr >= 0.10 -> Triple(14.0, HealthLevel.WARN, "平稳")
                sr >= 0.0 -> Triple(9.0, HealthLevel.WARN, "偏低")
                else -> {
                    alerts.add("本期净支出大于收入，结余率为负")
                    Triple(3.0, HealthLevel.RISK, "入不敷出")
                }
            }
            earnedPoints += srPts
            maxPoints += 20.0
            HealthMetricItem(
                title = t("本期净利率", "本期储蓄率"),
                valueText = pctStr(sr),
                ratio01 = (sr.toFloat().coerceAtLeast(0f) / 0.8f).coerceIn(0f, 1f),
                badge = srBadge,
                level = srLevel
            )
        } else {
            HealthMetricItem(
                title = t("本期净利率", "本期储蓄率"),
                valueText = "—",
                ratio01 = 0f,
                badge = "暂无收入",
                level = HealthLevel.NEUTRAL
            )
        }

        val score = if (maxPoints > 0.0) ((earnedPoints / maxPoints) * 100.0).roundToInt().coerceIn(0, 100) else 0
        val (grade, gradeLevel) = when {
            score >= 80 -> "稳健" to HealthLevel.GOOD
            score >= 60 -> "良好" to HealthLevel.WARN
            else -> "需关注" to HealthLevel.RISK
        }

        // Asset Allocation Slices
        val cashAmt = k.cashTotal.coerceAtLeast(0.0)
        val stockAmt = k.equityFmv.coerceAtLeast(0.0)
        val insAmt = k.insurance.coerceAtLeast(0.0)
        val otherAmt = (totalAssets - cashAmt - stockAmt - insAmt).coerceAtLeast(0.0)
        val allocDenom = (cashAmt + stockAmt + insAmt + otherAmt).coerceAtLeast(1.0)

        val rawSlices = listOf(
            AssetAllocationSlice(t("现金及等价物", "现金活钱"), cashAmt, (cashAmt / allocDenom).toFloat(), Color(0xFF007AFF)),
            AssetAllocationSlice(t("权益持仓", "股票"), stockAmt, (stockAmt / allocDenom).toFloat(), Color(0xFF5856D6)),
            AssetAllocationSlice(t("保单现金价值", "保险"), insAmt, (insAmt / allocDenom).toFloat(), Color(0xFF30B0C7)),
            AssetAllocationSlice(t("养老及其他", "其他资产"), otherAmt, (otherAmt / allocDenom).toFloat(), Color(0xFFAF52DE))
        ).filter { it.amount >= 0.01 }

        if (totalAssets > 0.01 && stockAmt / totalAssets > 0.65) {
            alerts.add("权益持仓占比 ${pctStr(stockAmt / totalAssets)}，波动风险偏集中")
        }

        return FinancialHealthReport(
            score = score,
            grade = grade,
            level = gradeLevel,
            metrics = listOf(debtMetric, currentMetric, liquidMetric, savingsMetric),
            allocations = rawSlices,
            alerts = alerts
        )
    }

    private fun pctStr(v: Double): String {
        val p = v * 100.0
        return if (abs(p) >= 100.0) String.format(Locale.US, "%.0f%%", p)
        else String.format(Locale.US, "%.1f%%", p)
    }

    private data class Quint<A, B, C, D, E>(
        val first: A,
        val second: B,
        val third: C,
        val fourth: D,
        val fifth: E
    )
}
