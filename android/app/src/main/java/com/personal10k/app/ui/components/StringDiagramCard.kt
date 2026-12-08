package com.personal10k.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal10k.app.data.remote.MobileDiagramDto
import com.personal10k.app.ui.theme.AppleCard
import com.personal10k.app.ui.theme.LocalP10kPalette
import com.personal10k.app.ui.theme.MoneyFmt

/**
 * Zero-collision portrait-native interactive 5-node Form 10-K String Diagram.
 * Exact geometric lane separation ensures zero label overlap across all phone widths (320dp - 460dp).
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
    val haptic = LocalHapticFeedback.current
    val active = selectedNode?.takeIf { it != "ALL" }

    fun t(std: String, plain: String) = if (plainTerm) plain else std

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
                "CI_TO_NW" -> "in"
                "NW_TO_BS" -> "out"
                else -> "dim"
            }
            "CF" -> when (wire) {
                "NI_STEM", "NI_TO_CF" -> "in"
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
        "idle_stop" -> palette.negative.copy(alpha = 0.52f)
        "dim" -> palette.ink3.copy(alpha = 0.16f)
        else -> if (palette.isDark) Color(0xFF636366) else Color(0xFFA0A0A8)
    }

    fun wireWidthDp(role: String): Dp = when (role) {
        "in", "out", "stop" -> 2.4.dp
        "dim" -> 1.2.dp
        else -> 1.6.dp
    }

    fun nodeAccent(nodeId: String): Color = when (nodeId) {
        "IS" -> palette.accent
        "CI" -> palette.indigo
        "NW" -> palette.purple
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

    AppleCard(modifier = modifier, cornerRadius = 22.dp, padding = 16.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = t("财务勾稽 · String Diagram", "资金流动图 · String Diagram"),
                    style = MaterialTheme.typography.titleMedium,
                    fontSize = 15.sp,
                    color = palette.ink
                )
                Text(
                    text = "${diagram.periodLabel} · 轻点任意节点查看对应主表",
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 11.5.sp,
                    color = palette.ink3
                )
            }
            if (active != null) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(palette.accentSoft)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectNode(null)
                        }
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "重置全览",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.accent,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // Generous 344dp portrait canvas with strictly separated horizontal lanes
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(344.dp)
        ) {
            val w = maxWidth
            val nodeW = (w * 0.42f).coerceIn(114.dp, 166.dp)
            val nodeH = 58.dp
            val bsW = (w * 0.72f).coerceIn(210.dp, 280.dp)
            val bsH = 62.dp

            val leftCx = w * 0.24f
            val rightCx = w * 0.76f
            val midCx = w * 0.50f

            val row1Top = 28.dp
            val row2Top = 152.dp
            val row3Top = 276.dp

            Canvas(modifier = Modifier.fillMaxSize()) {
                val cw = size.width
                val lCx = cw * 0.24f
                val rCx = cw * 0.76f
                val mCx = cw * 0.50f

                val r1Top = row1Top.toPx()
                val r1Bot = (row1Top + nodeH).toPx()
                val r2Top = row2Top.toPx()
                val r2Bot = (row2Top + nodeH).toPx()
                val r3Top = row3Top.toPx()

                val nHalfW = nodeW.toPx() / 2f
                val bsHalfW = bsW.toPx() / 2f
                val dash = PathEffect.dashPathEffect(floatArrayOf(9f, 7f), 0f)

                fun drawWire(path: Path, wireId: String, dashed: Boolean = false) {
                    val role = wireRole(wireId)
                    drawPath(
                        path = path,
                        color = wireColor(role),
                        style = Stroke(
                            width = wireWidthDp(role).toPx(),
                            cap = StrokeCap.Round,
                            pathEffect = if (dashed) dash else null
                        )
                    )
                }

                // 1. Top input: Revenue/Interest -> IS
                drawWire(Path().apply {
                    moveTo(lCx, 18.dp.toPx())
                    lineTo(lCx, r1Top)
                }, "IN_REV")

                // 2. Top input: OCI -> CI
                drawWire(Path().apply {
                    moveTo(rCx, 18.dp.toPx())
                    lineTo(rCx, r1Top)
                }, "IN_OCI")

                // 3. Far-left Ground-Stop Outflow from IS (x = 11% lane, completely isolated from center fork!)
                val stopX = (lCx - nHalfW * 0.62f).coerceAtLeast(18.dp.toPx())
                val stopEndY = r1Bot + 24.dp.toPx()
                val stopRole = wireRole("STOP")
                drawWire(Path().apply {
                    moveTo(stopX, r1Bot)
                    lineTo(stopX, stopEndY)
                }, "STOP", dashed = true)
                val gCol = wireColor(stopRole)
                val gW = 1.8.dp.toPx()
                drawLine(gCol, Offset(stopX - 9.dp.toPx(), stopEndY + 2.dp.toPx()), Offset(stopX + 9.dp.toPx(), stopEndY + 2.dp.toPx()), gW, StrokeCap.Round)
                drawLine(gCol, Offset(stopX - 5.5.dp.toPx(), stopEndY + 6.dp.toPx()), Offset(stopX + 5.5.dp.toPx(), stopEndY + 6.dp.toPx()), gW, StrokeCap.Round)
                drawLine(gCol, Offset(stopX - 2.dp.toPx(), stopEndY + 10.dp.toPx()), Offset(stopX + 2.dp.toPx(), stopEndY + 10.dp.toPx()), gW, StrokeCap.Round)

                // 4. Center Fork Junction (Net Income splits to CI and CF without double-counting OCI)
                val stemStartX = lCx + nHalfW * 0.36f
                val forkX = cw * 0.45f
                val forkY = r1Bot + 24.dp.toPx()
                drawWire(Path().apply {
                    moveTo(stemStartX, r1Bot)
                    cubicTo(stemStartX, r1Bot + 14.dp.toPx(), forkX, forkY - 12.dp.toPx(), forkX, forkY)
                }, "NI_STEM")

                // 4a. Fork -> CI bottom-left port
                val ciInX = rCx - nHalfW * 0.56f
                drawWire(Path().apply {
                    moveTo(forkX, forkY)
                    cubicTo(forkX + 18.dp.toPx(), forkY, ciInX, r1Bot + 20.dp.toPx(), ciInX, r1Bot)
                }, "NI_TO_CI")

                // 4b. Fork -> CF top-right port
                val cfInX = lCx + nHalfW * 0.32f
                drawWire(Path().apply {
                    moveTo(forkX, forkY)
                    cubicTo(forkX, forkY + 20.dp.toPx(), cfInX, r2Top - 20.dp.toPx(), cfInX, r2Top)
                }, "NI_TO_CF")

                val forkRole = wireRole("NI_STEM")
                drawCircle(
                    color = wireColor(forkRole),
                    radius = if (forkRole == "in" || forkRole == "out") 4.5.dp.toPx() else 3.4.dp.toPx(),
                    center = Offset(forkX, forkY)
                )

                // 5. Far-right lane: CI -> EQ (x = 82% lane, completely separated from center fork!)
                val ciOutX = rCx + nHalfW * 0.24f
                drawWire(Path().apply {
                    moveTo(ciOutX, r1Bot)
                    lineTo(ciOutX, r2Top)
                }, "CI_TO_NW")

                // 6. CF -> BS (left diagonal)
                val bsLeftIn = mCx - bsHalfW * 0.48f
                drawWire(Path().apply {
                    moveTo(lCx, r2Bot)
                    cubicTo(lCx, r2Bot + 28.dp.toPx(), bsLeftIn, r3Top - 28.dp.toPx(), bsLeftIn, r3Top)
                }, "CF_TO_BS")

                // 7. EQ -> BS (right diagonal)
                val bsRightIn = mCx + bsHalfW * 0.48f
                drawWire(Path().apply {
                    moveTo(rCx, r2Bot)
                    cubicTo(rCx, r2Bot + 28.dp.toPx(), bsRightIn, r3Top - 28.dp.toPx(), bsRightIn, r3Top)
                }, "NW_TO_BS")
            }

            // Strictly separated centered Wire Labels (mathematically zero collision)
            CenteredWirePill(
                text = "${t("收入", "进账")} ${MoneyFmt.wanShort(diagram.opRev + diagram.finRev, masked)}",
                color = wireColor(wireRole("IN_REV")),
                centerX = leftCx,
                topY = 2.dp
            )
            CenteredWirePill(
                text = "OCI ${MoneyFmt.wanShort(diagram.ociMtm, masked)}",
                color = wireColor(wireRole("IN_OCI")),
                centerX = rightCx,
                topY = 2.dp
            )
            CenteredWirePill(
                text = "${t("费用与税", "消费")}",
                color = wireColor(wireRole("STOP")),
                centerX = (leftCx - nodeW * 0.31f).coerceAtLeast(30.dp),
                topY = row1Top + nodeH + 38.dp
            )
            CenteredWirePill(
                text = "${t("净利润", "净攒")} ${MoneyFmt.wanShort(diagram.netIncome, masked)}",
                color = wireColor(wireRole("NI_STEM")),
                centerX = w * 0.48f,
                topY = row1Top + nodeH + 34.dp
            )
            CenteredWirePill(
                text = "${t("综合", "总盈")} ${MoneyFmt.wanShort(diagram.compIncome, masked)}",
                color = wireColor(wireRole("CI_TO_NW")),
                centerX = rightCx + nodeW * 0.12f,
                topY = row1Top + nodeH + 14.dp
            )
            CenteredWirePill(
                text = "${t("期末现金", "活钱")} ${MoneyFmt.wanShort(diagram.endCash, masked)}",
                color = wireColor(wireRole("CF_TO_BS")),
                centerX = leftCx + 6.dp,
                topY = row2Top + nodeH + 22.dp
            )
            CenteredWirePill(
                text = "${t("股东权益", "净身家")} ${MoneyFmt.wanShort(diagram.endEquity, masked)}",
                color = wireColor(wireRole("NW_TO_BS")),
                centerX = rightCx - 6.dp,
                topY = row2Top + nodeH + 22.dp
            )

            // 5 Interactive Statement Nodes
            DiagramNodeBox(
                code = "IS",
                title = t("利润表", "收支表"),
                metric = MoneyFmt.wanShort(diagram.netIncome, masked),
                accent = nodeAccent("IS"),
                selected = active == "IS",
                dimmed = !nodeConnected("IS"),
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectNode(if (active == "IS") null else "IS")
                },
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
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectNode(if (active == "CI") null else "CI")
                },
                modifier = Modifier
                    .offset(x = rightCx - nodeW / 2, y = row1Top)
                    .width(nodeW)
                    .height(nodeH)
            )

            DiagramNodeBox(
                code = "CF",
                title = t("现金流量", "现金流水"),
                metric = MoneyFmt.wanShort(diagram.endCash, masked),
                accent = nodeAccent("CF"),
                selected = active == "CF",
                dimmed = !nodeConnected("CF"),
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectNode(if (active == "CF") null else "CF")
                },
                modifier = Modifier
                    .offset(x = leftCx - nodeW / 2, y = row2Top)
                    .width(nodeW)
                    .height(nodeH)
            )

            DiagramNodeBox(
                code = "EQ",
                title = t("股东权益", "净资产"),
                metric = MoneyFmt.wanShort(diagram.endEquity, masked),
                accent = nodeAccent("NW"),
                selected = active == "NW",
                dimmed = !nodeConnected("NW"),
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectNode(if (active == "NW") null else "NW")
                },
                modifier = Modifier
                    .offset(x = rightCx - nodeW / 2, y = row2Top)
                    .width(nodeW)
                    .height(nodeH)
            )

            DiagramNodeBox(
                code = "BS",
                title = t("资产负债表", "家底快照"),
                metric = "${t("总资产", "总家底")} ${MoneyFmt.wan(diagram.totalAssets, masked)} · ${t("负债", "欠款")} ${MoneyFmt.wan(diagram.totalLiab, masked)}",
                accent = nodeAccent("BS"),
                selected = active == "BS",
                dimmed = !nodeConnected("BS"),
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectNode(if (active == "BS") null else "BS")
                },
                modifier = Modifier
                    .offset(x = midCx - bsW / 2, y = row3Top)
                    .width(bsW)
                    .height(bsH)
            )
        }

        Spacer(Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            LegendDot(palette.accent, "上游流入")
            LegendDot(palette.positive, "下游流出")
            LegendDot(palette.negative, t("成本费用税", "消费流出"))
        }
    }
}

@Composable
private fun CenteredWirePill(
    text: String,
    color: Color,
    centerX: Dp,
    topY: Dp
) {
    val palette = LocalP10kPalette.current
    val pillW = 88.dp
    Box(
        modifier = Modifier
            .offset(x = (centerX - pillW / 2).coerceAtLeast(0.dp), y = topY)
            .width(pillW),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = 9.5.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium,
            color = color,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .clip(RoundedCornerShape(5.dp))
                .background(palette.surface.copy(alpha = 0.92f))
                .padding(horizontal = 4.dp, vertical = 1.dp)
        )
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
    val shape = RoundedCornerShape(16.dp)

    val scale by animateFloatAsState(
        targetValue = if (selected) 1.03f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
        label = "nodeScale"
    )
    val bgColor by animateColorAsState(
        targetValue = when {
            selected -> accent.copy(alpha = if (palette.isDark) 0.22f else 0.10f)
            else -> if (palette.isDark) Color(0xFF26262A) else Color(0xFFF9F9FB)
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
            .scale(scale)
            .alpha(if (dimmed) 0.36f else 1f)
            .then(
                if (selected && !palette.isDark) {
                    Modifier.shadow(6.dp, shape, spotColor = accent.copy(alpha = 0.25f))
                } else Modifier
            )
            .clip(shape)
            .background(bgColor)
            .border(if (selected) 1.8.dp else 0.8.dp, borderColor, shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(accent)
            )
            Text(
                text = code,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                color = if (selected) accent else palette.ink3
            )
            Text(
                text = title,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.height(3.dp))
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
private fun LegendDot(color: Color, label: String) {
    val palette = LocalP10kPalette.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(label, fontSize = 10.5.sp, color = palette.ink3)
    }
}
