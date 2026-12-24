package com.personal10k.app.ui.screens

import androidx.compose.ui.graphics.Color
import com.personal10k.app.data.remote.MobileSnapshotDto
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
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
 * Honest, zero-illusion, continuous-sensitivity financial health analyzer.
 * - Excludes volatile stocks from risk-free net cash cushion (`quasiLiquid - currLiab`).
 * - Excludes locked rent deposit & pending company reimbursements from short-debt coverage (`quickCashRatio`).
 * - Evaluates debt burden against freely deployable financial assets so illiquid/unverified insurance policies never mask leverage.
 * - Evaluates asset liquidity lockup & stock concentration within deployable financial assets.
 * - Combines accrual savings rate with real operating cash flow (`CFO`) and partial-month cut-off realism.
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
        val nonCurrLiab = k.nonCurrLiab.coerceAtLeast(0.0)

        val cashAmt = k.cashTotal.coerceAtLeast(0.0)
        val recvAmt = k.receivables.coerceAtLeast(0.0)
        // Exact derivation even on pre-upgrade cached snapshots (CURR_ASSETS = CASH_TOTAL + A_SHORT_INV + A_RECV)
        val shortInvAmt = if (k.shortTermInv > 0.005) {
            k.shortTermInv
        } else {
            (currAssets - cashAmt - recvAmt).coerceAtLeast(0.0)
        }
        val quasiLiquid = if (k.quasiLiquidCash > 0.005) {
            k.quasiLiquidCash
        } else {
            cashAmt + shortInvAmt
        }
        val stockAmt = k.equityFmv.coerceAtLeast(0.0)
        val insAmt = k.insurance.coerceAtLeast(0.0)
        val retireAmt = k.retirement.coerceAtLeast(0.0)
        val freelyDeployable = if (k.freelyDeployableAssets > 0.005) {
            k.freelyDeployableAssets
        } else {
            quasiLiquid + stockAmt
        }
        // Strict risk-free net quasi-liquid cushion (never includes volatile stocks!)
        val strictNetQuasi = quasiLiquid - currLiab

        val periodDays = if (k.periodDays > 0) {
            k.periodDays
        } else {
            val activeOpt = snapshot.periods.firstOrNull { it.key == snapshot.activePeriodKey }
            runCatching {
                if (activeOpt != null && activeOpt.startDate.length >= 10 && activeOpt.endDate.length >= 10) {
                    (ChronoUnit.DAYS.between(
                        LocalDate.parse(activeOpt.startDate.take(10)),
                        LocalDate.parse(activeOpt.endDate.take(10))
                    ).toInt() + 1).coerceAtLeast(1)
                } else 30
            }.getOrDefault(30)
        }

        val alerts = mutableListOf<String>()
        var earnedPoints = 0.0
        var maxPoints = 0.0

        // 1. Deployable-Asset Debt Burden (weight 25)
        // Prevents locked/unverified insurance policies from artificially diluting short-term consumer/installment leverage,
        // while also catching heavy long-term mortgages when full-asset debt ratio is higher.
        val shortDebtOnDeployable = when {
            freelyDeployable > 0.01 -> (currLiab / freelyDeployable).coerceAtLeast(0.0)
            currLiab > 0.01 -> 1.0
            else -> 0.0
        }
        val fullAssetDebtRatio = if (totalAssets > 0.01) (totalLiab / totalAssets).coerceAtLeast(0.0) else 0.0
        val useDeployableBasis = nonCurrLiab < 0.01 || shortDebtOnDeployable >= fullAssetDebtRatio
        val effDebtRatio = if (useDeployableBasis) shortDebtOnDeployable else fullAssetDebtRatio
        val debtPts = lerpCurve(
            effDebtRatio,
            listOf(0.0 to 25.0, 0.15 to 21.5, 0.30 to 17.0, 0.50 to 10.0, 0.75 to 3.0, 1.0 to 0.0)
        )
        val (debtLevel, debtBadge) = when {
            effDebtRatio <= 0.005 -> HealthLevel.GOOD to "无负债"
            effDebtRatio <= 0.15 -> HealthLevel.GOOD to "低杠杆"
            effDebtRatio <= 0.35 -> HealthLevel.WARN to "适度承压"
            else -> {
                val label = if (useDeployableBasis) t("可变现负债率", "自由资产欠款比") else t("综合负债率", "总欠款比例")
                alerts.add("$label ${pctStr(effDebtRatio)}，刚性债务负担偏重")
                HealthLevel.RISK to "高杠杆"
            }
        }
        earnedPoints += debtPts
        maxPoints += 25.0
        val debtMetric = HealthMetricItem(
            title = if (useDeployableBasis) t("可变现负债率", "自由资产欠款比") else t("综合负债率", "总欠款比例"),
            valueText = pctStr(effDebtRatio),
            ratio01 = barRatio(debtPts, 25.0),
            badge = debtBadge,
            level = debtLevel
        )

        // 2. Quasi-Liquid Short-Debt Coverage Ratio (weight 20)
        // Strictly (cash + MMF + 0-fee liquid short-term products) / currLiab — excludes rent deposit & uncollected reimbursements.
        val hasShortDebt = currLiab >= 1.0
        val quickRatio = if (hasShortDebt) quasiLiquid / currLiab else null
        val (qrPts, qrLevel, qrBadge, qrText) = if (!hasShortDebt) {
            Quad(20.0, HealthLevel.GOOD, "无短债", "无短债")
        } else {
            val qr = quickRatio!!
            val pts = lerpCurve(
                qr,
                listOf(0.5 to 0.0, 1.0 to 6.0, 1.5 to 11.5, 2.0 to 15.5, 2.5 to 18.0, 3.5 to 20.0)
            )
            val txt = String.format(Locale.US, "%.2fx", qr)
            when {
                qr >= 2.2 -> Quad(pts, HealthLevel.GOOD, "充裕", txt)
                qr >= 1.3 -> Quad(pts, HealthLevel.WARN, "紧平衡", txt)
                else -> {
                    alerts.add("${t("准活钱偿债比", "准活钱盖短债")}仅 $txt（已剔除押金与待报销），短期偿债偏紧")
                    Quad(pts, HealthLevel.RISK, "吃紧", txt)
                }
            }
        }
        earnedPoints += qrPts
        maxPoints += 20.0
        val quickMetric = HealthMetricItem(
            title = t("准活钱偿债比", "准活钱盖短债"),
            valueText = qrText,
            ratio01 = barRatio(qrPts, 20.0),
            badge = qrBadge,
            level = qrLevel
        )

        // 3. Risk-Free Net Cash Cushion (weight 20)
        // Unencumbered risk-free money after setting aside 100% of 1-year short-term debt, as share of total assets.
        val netCashShare = if (totalAssets > 0.01) strictNetQuasi / totalAssets else 0.0
        val liqPts = lerpCurve(
            netCashShare,
            listOf(-0.15 to 0.0, 0.0 to 4.0, 0.08 to 11.0, 0.15 to 16.0, 0.25 to 20.0)
        )
        val (liqLevel, liqBadge) = when {
            strictNetQuasi < 0.0 -> {
                alerts.add("准活钱不足以覆盖一年内短债（已剔除股票），存在流动性错配")
                HealthLevel.RISK to "净透支"
            }
            netCashShare >= 0.15 -> HealthLevel.GOOD to "厚实"
            netCashShare >= 0.07 -> HealthLevel.WARN to "偏薄"
            else -> {
                alerts.add("扣完短债后的无风险净活钱仅占总资产 ${pctStr(netCashShare)}，安全垫单薄")
                HealthLevel.RISK to "单薄"
            }
        }
        earnedPoints += liqPts
        maxPoints += 20.0
        val liquidMetric = HealthMetricItem(
            title = t("净活钱安全垫", "扣债净活钱"),
            valueText = pctStr(netCashShare),
            ratio01 = barRatio(liqPts, 20.0),
            badge = liqBadge,
            level = liqLevel
        )

        // 4. Asset Liquidity & Concentration Structure (weight 15)
        // Quantifies share of freely deployable financial assets vs locked policies/pension/deposits, plus equity concentration.
        val deployableShare = if (totalAssets > 0.01) freelyDeployable / totalAssets else 0.0
        val baseStructPts = lerpCurve(
            deployableShare,
            listOf(0.15 to 2.0, 0.30 to 7.5, 0.45 to 11.5, 0.65 to 15.0)
        )
        val eqInDeployable = if (freelyDeployable > 0.01) stockAmt / freelyDeployable else 0.0
        val concPenalty = if (eqInDeployable > 0.60) {
            lerpCurve(eqInDeployable, listOf(0.60 to 0.0, 0.90 to 4.0))
        } else 0.0
        val structPts = (baseStructPts - concPenalty).coerceIn(0.0, 15.0)
        val (structLevel, structBadge) = when {
            eqInDeployable > 0.65 -> {
                alerts.add("可支配金融资产中股票占比达 ${pctStr(eqInDeployable)}，权益波动集中")
                HealthLevel.WARN to "权益集中"
            }
            deployableShare >= 0.50 -> HealthLevel.GOOD to "灵活"
            deployableShare >= 0.30 -> HealthLevel.WARN to "锁仓偏重"
            else -> HealthLevel.RISK to "高度锁定"
        }
        val lockedShare = if (totalAssets > 0.01) (totalAssets - freelyDeployable).coerceAtLeast(0.0) / totalAssets else 0.0
        if (lockedShare > 0.55) {
            alerts.add("保单、受限社保及押金垫款占总资产 ${pctStr(lockedShare)}，可随时变现比例偏低")
        }
        earnedPoints += structPts
        maxPoints += 15.0
        val structMetric = HealthMetricItem(
            title = t("可变现资产比", "随时可动用比"),
            valueText = pctStr(deployableShare),
            ratio01 = barRatio(structPts, 15.0),
            badge = structBadge,
            level = structLevel
        )

        // 5. Savings & Operating Cash Conversion Quality (weight 20)
        // Tests both accrual net margin (capped on incomplete <25d periods that may omit monthly rent) AND real operating cash flow (CFO).
        val periodRev = (d.opRev + d.finRev).takeIf { it >= 1.0 } ?: k.ytdIncome.takeIf { it >= 1.0 } ?: 0.0
        val periodNi = if ((d.opRev + d.finRev) >= 1.0) d.netIncome else k.ytdNetIncome
        val savingsMetric = if (periodRev >= 1.0) {
            val sr = periodNi / periodRev
            val isPartialMonth = periodDays in 1..24
            val rawAccrualPts = lerpCurve(
                sr,
                listOf(-0.30 to 0.0, 0.0 to 3.0, 0.15 to 7.0, 0.30 to 10.0, 0.50 to 12.0)
            )
            val accrualPts = if (isPartialMonth) rawAccrualPts.coerceAtMost(9.0) else rawAccrualPts
            val cfoRatio = d.cfo / periodRev
            val cfoPts = lerpCurve(
                cfoRatio,
                listOf(-0.50 to 1.0, 0.0 to 3.5, 0.20 to 6.5, 0.35 to 8.0)
            )
            val flowPts = (accrualPts + cfoPts).coerceIn(0.0, 20.0)

            val (flowLevel, flowBadge, flowValueText) = when {
                sr < 0.0 -> {
                    alerts.add("本期收不抵支（储蓄率 ${pctStr(sr)}），净资产发生净消耗")
                    Triple(HealthLevel.RISK, "入不敷出", pctStr(sr))
                }
                d.cfo < 0.0 && isPartialMonth -> {
                    alerts.add("本期账面结余为正，但经营现金流(CFO)为负，受报销垫款或前期账单偿付拖累")
                    Triple(HealthLevel.WARN, "半月·CFO负", pctStr(sr))
                }
                d.cfo < 0.0 -> {
                    alerts.add("本期账面结余为正，但经营现金流(CFO)为负，受报销垫款或前期账单偿付拖累")
                    Triple(HealthLevel.WARN, "账盈现亏", pctStr(sr))
                }
                isPartialMonth -> Triple(
                    if (flowPts >= 14.5) HealthLevel.GOOD else HealthLevel.WARN,
                    "非完整月",
                    pctStr(sr)
                )
                flowPts >= 15.5 -> Triple(HealthLevel.GOOD, "扎实", pctStr(sr))
                flowPts >= 10.0 -> Triple(HealthLevel.WARN, "平稳", pctStr(sr))
                else -> Triple(HealthLevel.RISK, "偏低", pctStr(sr))
            }
            earnedPoints += flowPts
            maxPoints += 20.0
            HealthMetricItem(
                title = t("储蓄与获现", "攒钱与现金流"),
                valueText = flowValueText,
                ratio01 = barRatio(flowPts, 20.0),
                badge = flowBadge,
                level = flowLevel
            )
        } else {
            HealthMetricItem(
                title = t("储蓄与获现", "攒钱与现金流"),
                valueText = "—",
                ratio01 = 0f,
                badge = "待入账",
                level = HealthLevel.NEUTRAL
            )
        }

        val score = if (maxPoints > 0.0) ((earnedPoints / maxPoints) * 100.0).roundToInt().coerceIn(0, 100) else 0
        val (grade, gradeLevel) = when {
            score >= 85 -> "稳健" to HealthLevel.GOOD
            score >= 70 -> "良好" to HealthLevel.GOOD
            score >= 55 -> "紧平衡" to HealthLevel.WARN
            else -> "承压" to HealthLevel.RISK
        }

        // Transparent 5-Slice Asset Allocation (explicitly separates 0-fee quasi-liquid products from locked pension/receivables)
        val otherRestrictedAmt = max(0.0, totalAssets - cashAmt - shortInvAmt - stockAmt - insAmt)
        val allocDenom = (cashAmt + shortInvAmt + stockAmt + insAmt + otherRestrictedAmt).coerceAtLeast(1.0)

        val rawSlices = listOf(
            AssetAllocationSlice(t("现金及等价物", "现金与朝朝宝"), cashAmt, (cashAmt / allocDenom).toFloat(), Color(0xFF007AFF)),
            AssetAllocationSlice(t("随取短期理财", "准活钱理财"), shortInvAmt, (shortInvAmt / allocDenom).toFloat(), Color(0xFF34C759)),
            AssetAllocationSlice(t("权益持仓", "股票与基金"), stockAmt, (stockAmt / allocDenom).toFloat(), Color(0xFF5856D6)),
            AssetAllocationSlice(t("长期保单账面", "长期保单"), insAmt, (insAmt / allocDenom).toFloat(), Color(0xFF30B0C7)),
            AssetAllocationSlice(t("受限社保及应收", "社保押金与待报销"), otherRestrictedAmt, (otherRestrictedAmt / allocDenom).toFloat(), Color(0xFFAF52DE))
        ).filter { it.amount >= 0.01 }

        return FinancialHealthReport(
            score = score,
            grade = grade,
            level = gradeLevel,
            metrics = listOf(debtMetric, quickMetric, liquidMetric, structMetric, savingsMetric),
            allocations = rawSlices,
            alerts = alerts.distinct()
        )
    }

    private fun lerpCurve(x: Double, knots: List<Pair<Double, Double>>): Double {
        if (knots.isEmpty()) return 0.0
        if (x <= knots.first().first) return knots.first().second
        if (x >= knots.last().first) return knots.last().second
        for (i in 0 until knots.lastIndex) {
            val (x0, y0) = knots[i]
            val (x1, y1) = knots[i + 1]
            if (x in x0..x1) {
                val ratio = if (abs(x1 - x0) < 1e-9) 0.0 else (x - x0) / (x1 - x0)
                return y0 + ratio * (y1 - y0)
            }
        }
        return knots.last().second
    }

    private fun barRatio(pts: Double, maxPts: Double): Float {
        if (maxPts <= 0.0) return 0f
        return (pts / maxPts).toFloat().coerceIn(0.06f, 1f)
    }

    private fun pctStr(v: Double): String {
        val p = v * 100.0
        return if (abs(p) >= 100.0) String.format(Locale.US, "%.0f%%", p)
        else String.format(Locale.US, "%.1f%%", p)
    }

    private data class Quad<A, B, C, D>(
        val first: A,
        val second: B,
        val third: C,
        val fourth: D
    )
}
