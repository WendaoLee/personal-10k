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
 * Strict CPA / CFA / US GAAP Form 10-K continuous-sensitivity financial health analyzer.
 *
 * Standard terminology (`plainTerm = false`):
 * 1. 可流通资产负债率 (Debt-to-Liquid-Assets Ratio) / 资产负债率 (Debt-to-Assets Ratio)
 * 2. 现金比率 (Cash Ratio = (Cash & Cash Equivalents + Short-Term Marketable Securities) / Current Liabilities)
 * 3. 净现金资产比 (Net Cash-to-Assets Ratio = (Cash & Cash Equivalents + Short-Term Marketable Securities - Current Liabilities) / Total Assets)
 * 4. 资产流动性比率 (Asset Liquidity Ratio = Marketable Financial Assets / Total Assets, penalized for equity concentration)
 * 5. 净利率（含净现比） (Net Profit Margin & Operating Cash Flow Conversion Quality)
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
        // Exact derivation even on pre-upgrade cached snapshots: CURR_ASSETS = CASH_TOTAL + A_SHORT_INV + A_RECV
        val shortInvAmt = if (k.shortTermInv > 0.005) {
            k.shortTermInv
        } else {
            (currAssets - cashAmt - recvAmt).coerceAtLeast(0.0)
        }
        // Cash & Cash Equivalents + Current Marketable Securities (numerator of textbook Cash Ratio)
        val cashAndShortInv = if (k.quasiLiquidCash > 0.005) {
            k.quasiLiquidCash
        } else {
            cashAmt + shortInvAmt
        }
        val stockAmt = k.equityFmv.coerceAtLeast(0.0)
        val insAmt = k.insurance.coerceAtLeast(0.0)
        // Total Liquid / Marketable Financial Assets (Cash & Equivalents + Short-Term & Long-Term Marketable Securities)
        val marketableAssets = if (k.freelyDeployableAssets > 0.005) {
            k.freelyDeployableAssets
        } else {
            cashAndShortInv + stockAmt
        }
        // Net Cash Position after Current Liabilities (strictly excludes volatile equity securities & receivables)
        val netCashPosition = cashAndShortInv - currLiab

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

        // 1. Debt-to-Liquid-Assets Ratio / Debt-to-Assets Ratio (weight 25)
        val shortDebtOnMarketable = when {
            marketableAssets > 0.01 -> (currLiab / marketableAssets).coerceAtLeast(0.0)
            currLiab > 0.01 -> 1.0
            else -> 0.0
        }
        val fullAssetDebtRatio = if (totalAssets > 0.01) (totalLiab / totalAssets).coerceAtLeast(0.0) else 0.0
        val useMarketableBasis = nonCurrLiab < 0.01 || shortDebtOnMarketable >= fullAssetDebtRatio
        val effDebtRatio = if (useMarketableBasis) shortDebtOnMarketable else fullAssetDebtRatio
        val debtPts = lerpCurve(
            effDebtRatio,
            listOf(0.0 to 25.0, 0.15 to 21.5, 0.30 to 17.0, 0.50 to 10.0, 0.75 to 3.0, 1.0 to 0.0)
        )
        val debtTitle = if (useMarketableBasis) {
            t("可流通资产负债率", "自由资产欠款比")
        } else {
            t("资产负债率", "总欠款比例")
        }
        val (debtLevel, debtBadge) = when {
            effDebtRatio <= 0.005 -> HealthLevel.GOOD to t("无负债", "无欠款")
            effDebtRatio <= 0.15 -> HealthLevel.GOOD to "低杠杆"
            effDebtRatio <= 0.35 -> HealthLevel.WARN to t("中等杠杆", "适度承压")
            else -> {
                alerts.add(
                    t(
                        "$debtTitle ${pctStr(effDebtRatio)}，刚性债务占可流通金融资产比重偏高",
                        "$debtTitle ${pctStr(effDebtRatio)}，短期欠款占可支配资产比重偏高"
                    )
                )
                HealthLevel.RISK to "高杠杆"
            }
        }
        earnedPoints += debtPts
        maxPoints += 25.0
        val debtMetric = HealthMetricItem(
            title = debtTitle,
            valueText = pctStr(effDebtRatio),
            ratio01 = barRatio(debtPts, 25.0),
            badge = debtBadge,
            level = debtLevel
        )

        // 2. Cash Ratio = (Cash & Cash Equivalents + Short-Term Marketable Securities) / Current Liabilities (weight 20)
        val hasCurrLiab = currLiab >= 1.0
        val cashRatio = if (hasCurrLiab) cashAndShortInv / currLiab else null
        val (crPts, crLevel, crBadge, crText) = if (!hasCurrLiab) {
            Quad(20.0, HealthLevel.GOOD, t("无流动负债", "无短债"), t("无流动负债", "无短债"))
        } else {
            val cr = cashRatio!!
            val pts = lerpCurve(
                cr,
                listOf(0.5 to 0.0, 1.0 to 6.0, 1.5 to 11.5, 2.0 to 15.5, 2.5 to 18.0, 3.5 to 20.0)
            )
            val txt = String.format(Locale.US, "%.2fx", cr)
            when {
                cr >= 2.2 -> Quad(pts, HealthLevel.GOOD, "充裕", txt)
                cr >= 1.3 -> Quad(pts, HealthLevel.WARN, t("适中", "紧平衡"), txt)
                else -> {
                    alerts.add(
                        t(
                            "现金比率仅 $txt（已剔除应收款项），短期偿债安全边际偏低",
                            "现金覆盖短债仅 $txt（已剔除押金与待报销），短期偿债偏紧"
                        )
                    )
                    Quad(pts, HealthLevel.RISK, t("偏低", "吃紧"), txt)
                }
            }
        }
        earnedPoints += crPts
        maxPoints += 20.0
        val cashRatioMetric = HealthMetricItem(
            title = t("现金比率", "现金盖短债"),
            valueText = crText,
            ratio01 = barRatio(crPts, 20.0),
            badge = crBadge,
            level = crLevel
        )

        // 3. Net Cash-to-Assets Ratio = (Cash & Short-Term Marketable Securities - Current Liabilities) / Total Assets (weight 20)
        val netCashRatio = if (totalAssets > 0.01) netCashPosition / totalAssets else 0.0
        val liqPts = lerpCurve(
            netCashRatio,
            listOf(-0.15 to 0.0, 0.0 to 4.0, 0.08 to 11.0, 0.15 to 16.0, 0.25 to 20.0)
        )
        val (liqLevel, liqBadge) = when {
            netCashPosition < 0.0 -> {
                alerts.add(
                    t(
                        "短期净现金头寸为负（现金及短期有价证券不足以覆盖流动负债），存在期限错配",
                        "现金与短期理财不足以覆盖一年内短债，存在流动性错配"
                    )
                )
                HealthLevel.RISK to t("净负债", "净透支")
            }
            netCashRatio >= 0.15 -> HealthLevel.GOOD to "充裕"
            netCashRatio >= 0.07 -> HealthLevel.WARN to "偏薄"
            else -> {
                alerts.add(
                    t(
                        "净现金资产比仅 ${pctStr(netCashRatio)}，扣除流动负债后的超额现金储备不足",
                        "扣完短债后的净现金仅占总资产 ${pctStr(netCashRatio)}，应急缓冲不足"
                    )
                )
                HealthLevel.RISK to t("不足", "单薄")
            }
        }
        earnedPoints += liqPts
        maxPoints += 20.0
        val netCashMetric = HealthMetricItem(
            title = t("净现金资产比", "净现金缓冲"),
            valueText = pctStr(netCashRatio),
            ratio01 = barRatio(liqPts, 20.0),
            badge = liqBadge,
            level = liqLevel
        )

        // 4. Asset Liquidity Ratio = Marketable Financial Assets / Total Assets (weight 15)
        val assetLiquidityRatio = if (totalAssets > 0.01) marketableAssets / totalAssets else 0.0
        val baseStructPts = lerpCurve(
            assetLiquidityRatio,
            listOf(0.15 to 2.0, 0.30 to 7.5, 0.45 to 11.5, 0.65 to 15.0)
        )
        val eqInMarketable = if (marketableAssets > 0.01) stockAmt / marketableAssets else 0.0
        val concPenalty = if (eqInMarketable > 0.60) {
            lerpCurve(eqInMarketable, listOf(0.60 to 0.0, 0.90 to 4.0))
        } else 0.0
        val structPts = (baseStructPts - concPenalty).coerceIn(0.0, 15.0)
        val (structLevel, structBadge) = when {
            eqInMarketable > 0.65 -> {
                alerts.add(
                    t(
                        "权益类证券占可流通金融资产达 ${pctStr(eqInMarketable)}，公允价值波动风险集中",
                        "可支配金融资产中股票占比达 ${pctStr(eqInMarketable)}，波动风险集中"
                    )
                )
                HealthLevel.WARN to "权益集中"
            }
            assetLiquidityRatio >= 0.50 -> HealthLevel.GOOD to t("高流动性", "灵活")
            assetLiquidityRatio >= 0.30 -> HealthLevel.WARN to t("受限偏高", "锁仓偏重")
            else -> HealthLevel.RISK to t("低流动性", "高度锁定")
        }
        val nonMarketableShare = if (totalAssets > 0.01) (totalAssets - marketableAssets).coerceAtLeast(0.0) / totalAssets else 0.0
        if (nonMarketableShare > 0.55) {
            alerts.add(
                t(
                    "非流通及受限资产（长期保单、养老受限基金及应收款项）占资产总计 ${pctStr(nonMarketableShare)}，资产变现弹性受限",
                    "长期保单、受限社保及押金垫款占总资产 ${pctStr(nonMarketableShare)}，可随时变现比例偏低"
                )
            )
        }
        earnedPoints += structPts
        maxPoints += 15.0
        val structMetric = HealthMetricItem(
            title = t("资产流动性比率", "可变现资产比"),
            valueText = pctStr(assetLiquidityRatio),
            ratio01 = barRatio(structPts, 15.0),
            badge = structBadge,
            level = structLevel
        )

        // 5. Net Profit Margin & Operating Cash Conversion (CFO / Revenue) (weight 20)
        val periodRev = (d.opRev + d.finRev).takeIf { it >= 1.0 } ?: k.ytdIncome.takeIf { it >= 1.0 } ?: 0.0
        val periodNi = if ((d.opRev + d.finRev) >= 1.0) d.netIncome else k.ytdNetIncome
        val profitQualityMetric = if (periodRev >= 1.0) {
            val netMargin = periodNi / periodRev
            val isPartialPeriod = periodDays in 1..24
            val rawAccrualPts = lerpCurve(
                netMargin,
                listOf(-0.30 to 0.0, 0.0 to 3.0, 0.15 to 7.0, 0.30 to 10.0, 0.50 to 12.0)
            )
            val accrualPts = if (isPartialPeriod) rawAccrualPts.coerceAtMost(9.0) else rawAccrualPts
            val ocfMargin = d.cfo / periodRev
            val cfoPts = lerpCurve(
                ocfMargin,
                listOf(-0.50 to 1.0, 0.0 to 3.5, 0.20 to 6.5, 0.35 to 8.0)
            )
            val flowPts = (accrualPts + cfoPts).coerceIn(0.0, 20.0)

            val (flowLevel, flowBadge, flowValueText) = when {
                netMargin < 0.0 -> {
                    alerts.add(
                        t(
                            "当期净利润为负（净利率 ${pctStr(netMargin)}），股东权益发生经营性损耗",
                            "本期收不抵支（储蓄率 ${pctStr(netMargin)}），净资产发生消耗"
                        )
                    )
                    Triple(HealthLevel.RISK, t("当期亏损", "入不敷出"), pctStr(netMargin))
                }
                d.cfo < 0.0 && isPartialPeriod -> {
                    alerts.add(
                        t(
                            "当期净利润为正，但经营活动现金流量净额（CFO）为负，营运资本受应收款项或前期应付款偿付占用",
                            "本期账面结余为正，但经营现金流为负，受报销垫款或前期账单偿付拖累"
                        )
                    )
                    Triple(HealthLevel.WARN, t("未满月·CFO为负", "半月·现金流出"), pctStr(netMargin))
                }
                d.cfo < 0.0 -> {
                    alerts.add(
                        t(
                            "当期净利润为正，但经营活动现金流量净额（CFO）为负（盈利现金比率 < 0），营运资本占用偏高",
                            "本期账面有结余但经营现金净流出，报销垫款或信用偿付占用现金"
                        )
                    )
                    Triple(HealthLevel.WARN, t("净现背离", "账盈现亏"), pctStr(netMargin))
                }
                isPartialPeriod -> Triple(
                    if (flowPts >= 14.5) HealthLevel.GOOD else HealthLevel.WARN,
                    t("非完整会计期", "非完整月"),
                    pctStr(netMargin)
                )
                flowPts >= 15.5 -> Triple(HealthLevel.GOOD, t("获现充沛", "扎实"), pctStr(netMargin))
                flowPts >= 10.0 -> Triple(HealthLevel.WARN, "平稳", pctStr(netMargin))
                else -> Triple(HealthLevel.RISK, "偏低", pctStr(netMargin))
            }
            earnedPoints += flowPts
            maxPoints += 20.0
            HealthMetricItem(
                title = t("净利率（含净现比）", "储蓄与现金流"),
                valueText = flowValueText,
                ratio01 = barRatio(flowPts, 20.0),
                badge = flowBadge,
                level = flowLevel
            )
        } else {
            HealthMetricItem(
                title = t("净利率（含净现比）", "储蓄与现金流"),
                valueText = "—",
                ratio01 = 0f,
                badge = t("无当期收入", "待入账"),
                level = HealthLevel.NEUTRAL
            )
        }

        val score = if (maxPoints > 0.0) ((earnedPoints / maxPoints) * 100.0).roundToInt().coerceIn(0, 100) else 0
        val (grade, gradeLevel) = when {
            score >= 85 -> "稳健" to HealthLevel.GOOD
            score >= 70 -> "良好" to HealthLevel.GOOD
            score >= 55 -> t("关注", "紧平衡") to HealthLevel.WARN
            else -> "承压" to HealthLevel.RISK
        }

        // Strict Form 10-K Balance Sheet 5-Category Asset Structure
        val otherRestrictedAmt = max(0.0, totalAssets - cashAmt - shortInvAmt - stockAmt - insAmt)
        val allocDenom = (cashAmt + shortInvAmt + stockAmt + insAmt + otherRestrictedAmt).coerceAtLeast(1.0)

        val rawSlices = listOf(
            AssetAllocationSlice(t("现金及现金等价物", "现金与货基"), cashAmt, (cashAmt / allocDenom).toFloat(), Color(0xFF007AFF)),
            AssetAllocationSlice(t("短期有价证券", "随取短期理财"), shortInvAmt, (shortInvAmt / allocDenom).toFloat(), Color(0xFF34C759)),
            AssetAllocationSlice(t("长期有价证券", "股票与基金"), stockAmt, (stockAmt / allocDenom).toFloat(), Color(0xFF5856D6)),
            AssetAllocationSlice(t("长期保单现金价值", "长期保单"), insAmt, (insAmt / allocDenom).toFloat(), Color(0xFF30B0C7)),
            AssetAllocationSlice(t("养老受限资产及应收款", "社保押金与待报销"), otherRestrictedAmt, (otherRestrictedAmt / allocDenom).toFloat(), Color(0xFFAF52DE))
        ).filter { it.amount >= 0.01 }

        return FinancialHealthReport(
            score = score,
            grade = grade,
            level = gradeLevel,
            metrics = listOf(debtMetric, cashRatioMetric, netCashMetric, structMetric, profitQualityMetric),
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
