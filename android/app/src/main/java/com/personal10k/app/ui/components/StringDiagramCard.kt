package com.personal10k.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal10k.app.data.remote.MobileDiagramDto
import com.personal10k.app.ui.theme.AppleCard
import com.personal10k.app.ui.theme.LocalP10kPalette
import com.personal10k.app.ui.theme.MoneyFmt

/**
 * Portrait-native interactive 5-node Form 10-K String Diagram.
 * Preserves exact US GAAP categorical flow topology (IS -> CI & CF fork, CI -> NW, NW & CF -> BS,
 * plus dashed electrical ground-stop for expense/tax outflow) with topological wire highlighting.
 */
@Composable
fun StringDiagramCard(
    diagram: MobileDiagramDto,
    selectedNode: String?, // null/"ALL", "IS", "CI", "NW", "CF", "BS"
    plainTerm: Boolean,
    masked: Boolean,
    onSelectNode: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalP10kPalette.current
    val active = selectedNode?.takeIf { it != "ALL" }

    fun t(std: String, plain: String) = if (plainTerm) plain else std

    // Determine semantic wire role when a node is focused
    fun wireRole(wire: String): String {
        if (active == null) return if (wire == "STOP") "idle_stop" else "idle"
        return when (active) {
            "IS" -> when (wire) {
                "IN_REV" -> "in"
                "STOP" -> "stop"
                "NI_STEM", "NI_TO_CI", "NI_TO_CF" -> "out"
                else -> "dim"
            }
            "CI" -> when (wire) {
                "IN_OCI", "NI_STEM", "NI_TO_CI" -> "in"
                "CI_TO_NW" -> "out"
                else -> "dim"
            }
            "NW" -> when (wire) {
                "IN_OPEN_EQ", "CI_TO_NW" -> "in"
                "NW_TO_BS" -> "out"
                else -> "dim"
            }
            "CF" -> when (wire) {
                "IN_OPEN_CASH", "NI_STEM", "NI_TO_CF" -> "in"
                "CF_TO_BS" -> "out"
                else -> "dim"
            }
            "BS" -> when (wire) {
                "CF_TO_BS", "NW_TO_BS" -> "in"
                else -> "dim"
            }
            else -> "idle"
        }
    }

    fun wireColor(role: String): Color = when (role) {
        "in" -> palette.accent
        "out" -> palette.positive
        "stop" -> palette.negative
        "idle_stop" -> palette.negative.copy(alpha = 0.55f)
        "dim" -> palette.ink3.copy(alpha = 0.16f)
        else -> if (palette.isDark) Color(0xFF636366) else Color(0xFF98989F)
    }

    fun wireWidthDp(role: String): Dp = when (role) {
        "in", "out", "stop" -> 2.4.dp
        "dim" -> 1.2.dp
        else -> 1.6.dp
    }

    fun nodeAccent(nodeId: String): Color = when (nodeId) {
        "IS" -> palette.accent
        "CI" -> palette.indigo
        "NW" -> Color(0xFFAF52DE)
        "CF" -> palette.teal
        "BS" -> palette.positive
        else -> palette.accent
    }

    fun nodeConnected(nodeId: String): Boolean {
        if (active == null || active == nodeId) return true
        return when (active) {
            "IS" -> nodeId in setOf("CI", "CF")
            "CI" -> nodeId in setOf("IS", "NW")
            "NW" -> nodeId in setOf("CI", "BS")
            "CF" -> nodeId in setOf("IS", "BS")
            "BS" -> nodeId in setOf("CF", "NW")
            else -> false
        }
    }

    AppleCard(modifier = modifier, cornerRadius = 22.dp, padding = 14.dp) {
        // Header strip inside card
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = t("财务勾稽 String Diagram", "资金流动图 · String Diagram"),
                    style = MaterialTheme.typography.titleMedium,
                    fontSize = 14.5.sp,
                    color = palette.ink
                )
                Text(
                    text = "${diagram.periodLabel} · 点击任意报表节点展开详情",
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 11.sp,
                    color = palette.ink3
                )
            }
            if (active != null) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.accentSoft)
                        .clickable { onSelectNode(null) }
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "全览",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.accent,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Portrait-native 5-Node Diagram Canvas + Interactive Touch Cards
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(312.dp)
        ) {
            val w = maxWidth
            val h = maxHeight

            // Fractional anchors (0..1) shared precisely by Canvas wires and overlaid Node cards
            val nodeW = (w * 0.41f).coerceIn(112.dp, 156.dp)
            val nodeH = 54.dp
            val bsW = (w * 0.62f).coerceIn(184.dp, 240.dp)
            val bsH = 58.dp

            val leftCx = w * 0.25f
            val rightCx = w * 0.75f
            val midCx = w * 0.50f

            val row1Top = 28.dp
            val row2Top = 134.dp
            val row3Top = 246.dp

            // Vector Wires Layer
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cw = size.width
                val ch = size.height
                val lCx = cw * 0.25f
                val rCx = cw * 0.75f
                val mCx = cw * 0.50f

                val r1Top = row1Top.toPx()
                val r1Bot = (row1Top + nodeH).toPx()
                val r1Mid = (r1Top + r1Bot) / 2f
                val r2Top = row2Top.toPx()
                val r2Bot = (row2Top + nodeH).toPx()
                val r3Top = row3Top.toPx()

                val nHalfW = nodeW.toPx() / 2f
                val bsHalfW = bsW.toPx() / 2f

                val dashEffect = PathEffect.dashPathEffect(floatArrayOf(9f, 7f), 0f)

                fun drawWire(path: Path, wireId: String, dashed: Boolean = false) {
                    val role = wireRole(wireId)
                    drawPath(
                        path = path,
                        color = wireColor(role),
                        style = Stroke(
                            width = wireWidthDp(role).toPx(),
                            cap = StrokeCap.Round,
                            pathEffect = if (dashed) dashEffect else null
                        )
                    )
                }

                // 1. Top input: Revenue/Interest -> IS
                drawWire(Path().apply {
                    moveTo(lCx, 4.dp.toPx())
                    lineTo(lCx, r1Top)
                }, "IN_REV")

                // 2. Top input: OCI -> CI
                drawWire(Path().apply {
                    moveTo(rCx, 4.dp.toPx())
                    lineTo(rCx, r1Top)
                }, "IN_OCI")

                // 3. IS Ground-Stop Outflow (dashed to left-bottom electrical ground)
                val stopStartX = lCx - nHalfW * 0.55f
                val stopEndX = (lCx - nHalfW + 8.dp.toPx()).coerceAtLeast(10.dp.toPx())
                val stopEndY = r1Bot + 24.dp.toPx()
                val stopRole = wireRole("STOP")
                drawWire(Path().apply {
                    moveTo(stopStartX, r1Bot)
                    cubicTo(stopStartX, r1Bot + 14.dp.toPx(), stopEndX, r1Bot + 10.dp.toPx(), stopEndX, stopEndY)
                }, "STOP", dashed = true)
                // Ground bars
                val gCol = wireColor(stopRole)
                val gStroke = 1.6.dp.toPx()
                drawLine(gCol, Offset(stopEndX - 8.dp.toPx(), stopEndY + 2.dp.toPx()), Offset(stopEndX + 8.dp.toPx(), stopEndY + 2.dp.toPx()), gStroke, StrokeCap.Round)
                drawLine(gCol, Offset(stopEndX - 5.dp.toPx(), stopEndY + 5.5.dp.toPx()), Offset(stopEndX + 5.dp.toPx(), stopEndY + 5.5.dp.toPx()), gStroke, StrokeCap.Round)
                drawLine(gCol, Offset(stopEndX - 2.dp.toPx(), stopEndY + 9.dp.toPx()), Offset(stopEndX + 2.dp.toPx(), stopEndY + 9.dp.toPx()), gStroke, StrokeCap.Round)

                // 4. Net Income Stem from IS -> Fork Junction Dot (center between rows 1 & 2)
                val forkX = lCx + nHalfW * 0.25f
                val forkY = r1Bot + 22.dp.toPx()
                drawWire(Path().apply {
                    moveTo(forkX, r1Bot)
                    lineTo(forkX, forkY)
                }, "NI_STEM")

                // 4a. Fork -> CI (curves smoothly up-right into left edge of CI)
                val ciLeftX = rCx - nHalfW
                drawWire(Path().apply {
                    moveTo(forkX, forkY)
                    cubicTo(
                        mCx + 4.dp.toPx(), forkY,
                        mCx - 6.dp.toPx(), r1Mid + 8.dp.toPx(),
                        ciLeftX, r1Mid + 8.dp.toPx()
                    )
                }, "NI_TO_CI")

                // 4b. Fork -> CF (flows cleanly down into CF top)
                drawWire(Path().apply {
                    moveTo(forkX, forkY)
                    cubicTo(forkX, forkY + 14.dp.toPx(), lCx + 10.dp.toPx(), r2Top - 14.dp.toPx(), lCx + 10.dp.toPx(), r2Top)
                }, "NI_TO_CF")

                // Junction fork dot
                val forkRole = wireRole("NI_STEM")
                drawCircle(
                    color = wireColor(forkRole),
                    radius = if (forkRole == "in" || forkRole == "out") 4.2.dp.toPx() else 3.2.dp.toPx(),
                    center = Offset(forkX, forkY)
                )

                // 5. Left margin bus: Opening Cash -> CF
                val cashInX = lCx - nHalfW * 0.48f
                drawWire(Path().apply {
                    moveTo(cashInX, r2Top - 22.dp.toPx())
                    lineTo(cashInX, r2Top)
                }, "IN_OPEN_CASH")

                // 6. CI -> NW (Comprehensive Income)
                drawWire(Path().apply {
                    moveTo(rCx - 12.dp.toPx(), r1Bot)
                    lineTo(rCx - 12.dp.toPx(), r2Top)
                }, "CI_TO_NW")

                // 7. Right input: Opening Equity -> NW
                val eqInX = rCx + nHalfW * 0.48f
                drawWire(Path().apply {
                    moveTo(eqInX, r2Top - 22.dp.toPx())
                    lineTo(eqInX, r2Top)
                }, "IN_OPEN_EQ")

                // 8. CF -> BS (Ending Cash & Investing/Financing)
                val bsLeftTarget = mCx - bsHalfW * 0.45f
                drawWire(Path().apply {
                    moveTo(lCx, r2Bot)
                    cubicTo(lCx, r2Bot + 26.dp.toPx(), bsLeftTarget, r3Top - 26.dp.toPx(), bsLeftTarget, r3Top)
                }, "CF_TO_BS")

                // 9. NW -> BS (Ending Equity)
                val bsRightTarget = mCx + bsHalfW * 0.45f
                drawWire(Path().apply {
                    moveTo(rCx, r2Bot)
                    cubicTo(rCx, r2Bot + 26.dp.toPx(), bsRightTarget, r3Top - 26.dp.toPx(), bsRightTarget, r3Top)
                }, "NW_TO_BS")
            }

            // Crisp Wire Micro-Labels
            WireTag(
                text = "${t("收入", "进账")} ${MoneyFmt.wanShort(diagram.opRev + diagram.finRev, masked)}",
                color = wireColor(wireRole("IN_REV")),
                modifier = Modifier.offset(x = leftCx - 38.dp, y = 4.dp)
            )
            WireTag(
                text = "OCI ${MoneyFmt.wanShort(diagram.ociMtm, masked)}",
                color = wireColor(wireRole("IN_OCI")),
                modifier = Modifier.offset(x = rightCx - 26.dp, y = 4.dp)
            )
            WireTag(
                text = "${t("净利润", "净攒")} ${MoneyFmt.wanShort(diagram.netIncome, masked)}",
                color = wireColor(wireRole("NI_STEM")),
                modifier = Modifier.offset(x = midCx - 28.dp, y = row1Top + nodeH + 14.dp)
            )
            WireTag(
                text = "${t("综合", "总盈")} ${MoneyFmt.wanShort(diagram.compIncome, masked)}",
                color = wireColor(wireRole("CI_TO_NW")),
                modifier = Modifier.offset(x = rightCx - 48.dp, y = row1Top + nodeH + 16.dp)
            )
            WireTag(
                text = "${t("期末现金", "活钱")} ${MoneyFmt.wanShort(diagram.endCash, masked)}",
                color = wireColor(wireRole("CF_TO_BS")),
                modifier = Modifier.offset(x = leftCx - 38.dp, y = row2Top + nodeH + 20.dp)
            )
            WireTag(
                text = "${t("股东权益", "净身家")} ${MoneyFmt.wanShort(diagram.endEquity, masked)}",
                color = wireColor(wireRole("NW_TO_BS")),
                modifier = Modifier.offset(x = rightCx - 42.dp, y = row2Top + nodeH + 20.dp)
            )

            // 5 Interactive Form 10-K Statement Nodes
            DiagramNodeBox(
                code = "IS",
                title = t("利润表", "收支表"),
                metric = MoneyFmt.wanShort(diagram.netIncome, masked),
                accent = nodeAccent("IS"),
                selected = active == "IS",
                dimmed = !nodeConnected("IS"),
                onClick = { onSelectNode(if (active == "IS") null else "IS") },
                modifier = Modifier
                    .offset(x = leftCx - nodeW / 2, y = row1Top)
                    .width(nodeW)
                    .height(nodeH)
            )

            DiagramNodeBox(
                code = "CI",
                title = t("综合收益", "总盈亏表"),
                metric = MoneyFmt.wanShort(diagram.compIncome, masked),
                accent = nodeAccent("CI"),
                selected = active == "CI",
                dimmed = !nodeConnected("CI"),
                onClick = { onSelectNode(if (active == "CI") null else "CI") },
                modifier = Modifier
                    .offset(x = rightCx - nodeW / 2, y = row1Top)
                    .width(nodeW)
                    .height(nodeH)
            )

            DiagramNodeBox(
                code = "CF",
                title = t("现金流量表", "现金流水"),
                metric = MoneyFmt.wanShort(diagram.endCash, masked),
                accent = nodeAccent("CF"),
                selected = active == "CF",
                dimmed = !nodeConnected("CF"),
                onClick = { onSelectNode(if (active == "CF") null else "CF") },
                modifier = Modifier
                    .offset(x = leftCx - nodeW / 2, y = row2Top)
                    .width(nodeW)
                    .height(nodeH)
            )

            DiagramNodeBox(
                code = "EQ",
                title = t("股东权益", "净资产变动"),
                metric = MoneyFmt.wanShort(diagram.endEquity, masked),
                accent = nodeAccent("NW"),
                selected = active == "NW",
                dimmed = !nodeConnected("NW"),
                onClick = { onSelectNode(if (active == "NW") null else "NW") },
                modifier = Modifier
                    .offset(x = rightCx - nodeW / 2, y = row2Top)
                    .width(nodeW)
                    .height(nodeH)
            )

            DiagramNodeBox(
                code = "BS",
                title = t("资产负债表", "家底快照"),
                metric = "${t("总资产", "总家底")} ${MoneyFmt.wan(diagram.totalAssets, masked)}",
                accent = nodeAccent("BS"),
                selected = active == "BS",
                dimmed = !nodeConnected("BS"),
                onClick = { onSelectNode(if (active == "BS") null else "BS") },
                modifier = Modifier
                    .offset(x = midCx - bsW / 2, y = row3Top)
                    .width(bsW)
                    .height(bsH)
            )
        }

        Spacer(Modifier.height(6.dp))

        // Minimalist String Diagram Legend
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            LegendDot(palette.accent, "流入")
            LegendDot(palette.positive, "流出")
            LegendDot(palette.negative, t("费用税流出", "消费流出"))
            LegendDot(palette.ink3, "点击节点钻取")
        }
    }
}

@Composable
private fun DiagramNodeBox(
    code: String,
    title: String,
    metric: String,
    accent: Color,
    selected: Boolean,
    dimmed: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalP10kPalette.current
    val shape = RoundedCornerShape(14.dp)

    val bgColor by animateColorAsState(
        targetValue = when {
            selected -> accent.copy(alpha = if (palette.isDark) 0.24f else 0.12f)
            else -> if (palette.isDark) Color(0xFF242428) else Color(0xFFFBFBFD)
        },
        animationSpec = tween(180),
        label = "nodeBg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) accent else palette.border,
        animationSpec = tween(180),
        label = "nodeBorder"
    )

    Column(
        modifier = modifier
            .alpha(if (dimmed) 0.42f else 1f)
            .then(
                if (selected && !palette.isDark) {
                    Modifier.shadow(4.dp, shape, spotColor = accent.copy(alpha = 0.25f))
                } else Modifier
            )
            .clip(shape)
            .background(bgColor)
            .border(if (selected) 1.8.dp else 1.dp, borderColor, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = code,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                color = if (selected) accent else palette.ink3
            )
            Text(
                text = title,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = metric,
            fontSize = 10.5.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) accent else palette.ink2,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun WireTag(
    text: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    val palette = LocalP10kPalette.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(palette.surface.copy(alpha = 0.88f))
            .padding(horizontal = 3.dp, vertical = 1.dp)
    ) {
        Text(
            text = text,
            fontSize = 9.5.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium,
            color = color,
            maxLines = 1
        )
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    val palette = LocalP10kPalette.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(label, fontSize = 10.sp, color = palette.ink3)
    }
}
