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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.TextStyle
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
 * Clean Apple-styled 3-column Left-to-Right 5-Node Form 10-K String Diagram.
 * Matches string-diagram-viz topology authentically without overlapping labels or vertical sprawl:
 *   Col 1: IS (+ dashed ground-stop below)
 *   Col 2: CI -> EQ (top/mid), CF (bottom)  [fed via Net Income fork junction]
 *   Col 3: BS (tall anchor receiving EQ & CF)
 */
@Composable
fun StringDiagramCard(
    diagram: MobileDiagramDto,
    selectedNode: String?, // null, "IS", "CI", "NW", "CF", "BS"
    plainTerm: Boolean,
    masked: Boolean,
    onSelectNode: (String?) -> Unit,
    onOpenFullStatement: (String) -> Unit,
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
                "STOP" -> "stop"
                "NI_STEM", "NI_TO_CI", "NI_TO_CF" -> "out"
                else -> "dim"
            }
            "CI" -> when (wire) {
                "NI_STEM", "NI_TO_CI" -> "in"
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
        "idle_stop" -> palette.negative.copy(alpha = 0.45f)
        "dim" -> palette.ink3.copy(alpha = 0.16f)
        else -> if (palette.isDark) Color(0xFF5A5A60) else Color(0xFFB5B5BE)
    }

    fun wireWidthDp(role: String): Dp = when (role) {
        "in", "out", "stop" -> 2.3.dp
        "dim" -> 1.1.dp
        else -> 1.5.dp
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
        // Clean Apple card header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "String Diagram",
                    style = MaterialTheme.typography.titleMedium,
                    fontSize = 15.sp,
                    color = palette.ink
                )
                Text(
                    text = diagram.periodLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.ink3
                )
            }
            if (active != null) {
                Text(
                    text = "全部",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.accent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectNode(null)
                        }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            } else {
                Text(
                    text = "轻点节点查表",
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 11.5.sp,
                    color = palette.ink3
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // Compact 188dp Left-to-Right 3-Column String Diagram (Zero text overlap!)
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(188.dp)
        ) {
            val w = maxWidth
            val colW = (w * 0.285f).coerceIn(84.dp, 118.dp)
            val gap = (w - colW * 3f) / 2f

            val col1X = 0.dp
            val col2X = colW + gap
            val col3X = (colW + gap) * 2f

            val midNodeH = 50.dp
            val midGap = 14.dp
            val ciTop = 4.dp
            val eqTop = ciTop + midNodeH + midGap          // 68.dp
            val cfTop = eqTop + midNodeH + midGap          // 132.dp

            val isH = 58.dp
            val isTop = eqTop - 4.dp                       // 64.dp (vertically balanced left anchor)

            val bsH = 116.dp
            val bsTop = eqTop + (midNodeH * 2 + midGap - bsH) / 2f // spans cleanly across EQ & CF

            Canvas(modifier = Modifier.fillMaxSize()) {
                val c1Right = colW.toPx()
                val c2Left = col2X.toPx()
                val c2Right = (col2X + colW).toPx()
                val c2MidX = (c2Left + c2Right) / 2f
                val c3Left = col3X.toPx()

                val isMidY = (isTop + isH / 2f).toPx()
                val isBotY = (isTop + isH).toPx()
                val ciMidY = (ciTop + midNodeH / 2f).toPx()
                val ciBotY = (ciTop + midNodeH).toPx()
                val eqTopY = eqTop.toPx()
                val eqMidY = (eqTop + midNodeH / 2f).toPx()
                val cfMidY = (cfTop + midNodeH / 2f).toPx()
                val bsTopPortY = (bsTop + bsH * 0.28f).toPx()
                val bsBotPortY = (bsTop + bsH * 0.72f).toPx()

                val forkX = (c1Right + c2Left) / 2f
                val dash = PathEffect.dashPathEffect(floatArrayOf(7f, 6f), 0f)

                fun drawWire(path: Path, id: String, dashed: Boolean = false) {
                    val role = wireRole(id)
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

                // 1. IS -> Ground-Stop (dashed red outflow straight under IS)
                val stopX = (colW * 0.5f).toPx()
                val stopEndY = isBotY + 26.dp.toPx()
                drawWire(Path().apply {
                    moveTo(stopX, isBotY)
                    lineTo(stopX, stopEndY)
                }, "STOP", dashed = true)
                val gCol = wireColor(wireRole("STOP"))
                val gStroke = 1.6.dp.toPx()
                drawLine(gCol, Offset(stopX - 9.dp.toPx(), stopEndY + 2.dp.toPx()), Offset(stopX + 9.dp.toPx(), stopEndY + 2.dp.toPx()), gStroke, StrokeCap.Round)
                drawLine(gCol, Offset(stopX - 5.5.dp.toPx(), stopEndY + 6.dp.toPx()), Offset(stopX + 5.5.dp.toPx(), stopEndY + 6.dp.toPx()), gStroke, StrokeCap.Round)
                drawLine(gCol, Offset(stopX - 2.dp.toPx(), stopEndY + 10.dp.toPx()), Offset(stopX + 2.dp.toPx(), stopEndY + 10.dp.toPx()), gStroke, StrokeCap.Round)

                // 2. IS -> Fork Junction Dot (Net Income stem)
                drawWire(Path().apply {
                    moveTo(c1Right, isMidY)
                    lineTo(forkX, isMidY)
                }, "NI_STEM")

                // 2a. Fork -> CI (curves up-right)
                drawWire(Path().apply {
                    moveTo(forkX, isMidY)
                    cubicTo(forkX + (c2Left - forkX) * 0.55f, isMidY, forkX + (c2Left - forkX) * 0.15f, ciMidY, c2Left, ciMidY)
                }, "NI_TO_CI")

                // 2b. Fork -> CF (curves down-right)
                drawWire(Path().apply {
                    moveTo(forkX, isMidY)
                    cubicTo(forkX + (c2Left - forkX) * 0.55f, isMidY, forkX + (c2Left - forkX) * 0.15f, cfMidY, c2Left, cfMidY)
                }, "NI_TO_CF")

                // Junction Fork Dot
                val forkRole = wireRole("NI_STEM")
                drawCircle(
                    color = wireColor(forkRole),
                    radius = if (forkRole == "in" || forkRole == "out") 3.8.dp.toPx() else 2.8.dp.toPx(),
                    center = Offset(forkX, isMidY)
                )

                // 3. CI -> EQ (vertical straight wire in Col 2)
                drawWire(Path().apply {
                    moveTo(c2MidX, ciBotY)
                    lineTo(c2MidX, eqTopY)
                }, "CI_TO_NW")

                // 4. EQ -> BS (upper-right smooth Bézier)
                val rMidX = (c2Right + c3Left) / 2f
                drawWire(Path().apply {
                    moveTo(c2Right, eqMidY)
                    cubicTo(rMidX, eqMidY, rMidX, bsTopPortY, c3Left, bsTopPortY)
                }, "NW_TO_BS")

                // 5. CF -> BS (lower-right smooth Bézier)
                drawWire(Path().apply {
                    moveTo(c2Right, cfMidY)
                    cubicTo(rMidX, cfMidY, rMidX, bsBotPortY, c3Left, bsBotPortY)
                }, "CF_TO_BS")
            }

            // Tiny crisp label under ground-stop (completely isolated in bottom-left empty space)
            Box(
                modifier = Modifier
                    .offset(x = col1X, y = isTop + isH + 40.dp)
                    .width(colW),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = t("费用与税", "消费流出"),
                    fontSize = 10.sp,
                    color = wireColor(wireRole("STOP")),
                    maxLines = 1
                )
            }

            // Col 1: IS
            DiagramNodeTile(
                code = "IS",
                title = t("利润表", "收支表"),
                value = MoneyFmt.wanShort(diagram.netIncome, masked),
                accent = nodeAccent("IS"),
                selected = active == "IS",
                dimmed = !nodeConnected("IS"),
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectNode(if (active == "IS") null else "IS")
                },
                modifier = Modifier.offset(x = col1X, y = isTop).width(colW).height(isH)
            )

            // Col 2: CI, EQ, CF
            DiagramNodeTile(
                code = "CI",
                title = t("综合收益", "总盈亏"),
                value = MoneyFmt.wanShort(diagram.compIncome, masked),
                accent = nodeAccent("CI"),
                selected = active == "CI",
                dimmed = !nodeConnected("CI"),
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectNode(if (active == "CI") null else "CI")
                },
                modifier = Modifier.offset(x = col2X, y = ciTop).width(colW).height(midNodeH)
            )

            DiagramNodeTile(
                code = "EQ",
                title = t("股东权益", "净资产"),
                value = MoneyFmt.wanShort(diagram.endEquity, masked),
                accent = nodeAccent("NW"),
                selected = active == "NW",
                dimmed = !nodeConnected("NW"),
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectNode(if (active == "NW") null else "NW")
                },
                modifier = Modifier.offset(x = col2X, y = eqTop).width(colW).height(midNodeH)
            )

            DiagramNodeTile(
                code = "CF",
                title = t("现金流", "现金"),
                value = MoneyFmt.wanShort(diagram.endCash, masked),
                accent = nodeAccent("CF"),
                selected = active == "CF",
                dimmed = !nodeConnected("CF"),
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectNode(if (active == "CF") null else "CF")
                },
                modifier = Modifier.offset(x = col2X, y = cfTop).width(colW).height(midNodeH)
            )

            // Col 3: BS (Tall Anchor Box)
            DiagramNodeTile(
                code = "BS",
                title = t("资产负债", "家底快照"),
                value = MoneyFmt.wan(diagram.totalAssets, masked),
                subValue = "${t("负债", "欠")} ${MoneyFmt.wan(diagram.totalLiab, masked)}",
                accent = nodeAccent("BS"),
                selected = active == "BS",
                dimmed = !nodeConnected("BS"),
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectNode(if (active == "BS") null else "BS")
                },
                modifier = Modifier.offset(x = col3X, y = bsTop).width(colW).height(bsH)
            )
        }

        Spacer(Modifier.height(12.dp))

        // Crisp Single-Line Interactive Flow Formula Bar (replaces cramped micro-labels on wires!)
        val formulaText = when (active) {
            "IS" -> "${t("收入", "进账")} ${MoneyFmt.wanShort(diagram.opRev + diagram.finRev, masked)} − ${t("费用税", "支出")} ${MoneyFmt.wanShort(diagram.totalOutflow, masked)} = ${t("净利润", "净攒")} ${MoneyFmt.wanShort(diagram.netIncome, masked)}"
            "CI" -> "${t("净利润", "净攒")} ${MoneyFmt.wanShort(diagram.netIncome, masked)} + OCI ${MoneyFmt.wanShort(diagram.ociMtm, masked)} = ${t("综合收益", "总变富")} ${MoneyFmt.wanShort(diagram.compIncome, masked)}"
            "NW" -> "${t("期初权益", "期初")} ${MoneyFmt.wan(diagram.begEquity, masked)} + ${t("综合收益", "变富")} ${MoneyFmt.wanShort(diagram.compIncome, masked)} = ${MoneyFmt.wan(diagram.endEquity, masked)}"
            "CF" -> "${t("期初现金", "期初")} ${MoneyFmt.wan(diagram.begCash, masked)} → ${t("期末现金", "活钱")} ${MoneyFmt.wan(diagram.endCash, masked)}"
            "BS" -> "${t("资产", "家底")} ${MoneyFmt.wan(diagram.totalAssets, masked)} = ${t("负债", "欠款")} ${MoneyFmt.wan(diagram.totalLiab, masked)} + ${t("权益", "净身家")} ${MoneyFmt.wan(diagram.endEquity, masked)}"
            else -> "${t("净利润", "净攒")}分叉入综合收益与现金流，最终汇入${t("资产负债表", "家底快照")}"
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(if (active != null) nodeAccent(active).copy(alpha = if (palette.isDark) 0.16f else 0.09f) else palette.canvas)
                .then(
                    if (active != null) Modifier.clickable { onOpenFullStatement(active) }
                    else Modifier
                )
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = formulaText,
                style = TextStyle(
                    fontSize = 11.5.sp,
                    fontWeight = if (active != null) FontWeight.Medium else FontWeight.Normal,
                    fontFeatureSettings = "tnum"
                ),
                color = if (active != null) palette.ink else palette.ink2,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (active != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "完整表",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = nodeAccent(active)
                    )
                    Icon(
                        Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = nodeAccent(active),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun DiagramNodeTile(
    code: String,
    title: String,
    value: String,
    subValue: String? = null,
    accent: Color,
    selected: Boolean,
    dimmed: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalP10kPalette.current
    val shape = RoundedCornerShape(14.dp)

    val scale by animateFloatAsState(
        targetValue = if (selected) 1.04f else 1f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMedium),
        label = "tileScale"
    )
    val bg by animateColorAsState(
        targetValue = when {
            selected -> accent.copy(alpha = if (palette.isDark) 0.24f else 0.11f)
            else -> if (palette.isDark) Color(0xFF262629) else Color(0xFFF9F9FB)
        },
        animationSpec = tween(160),
        label = "tileBg"
    )
    val borderCol by animateColorAsState(
        targetValue = if (selected) accent else palette.border,
        animationSpec = tween(160),
        label = "tileBorder"
    )

    Column(
        modifier = modifier
            .scale(scale)
            .alpha(if (dimmed) 0.35f else 1f)
            .then(
                if (selected && !palette.isDark) {
                    Modifier.shadow(5.dp, shape, spotColor = accent.copy(alpha = 0.25f))
                } else Modifier
            )
            .clip(shape)
            .background(bg)
            .border(if (selected) 1.6.dp else 0.75.dp, borderCol, shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 7.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(accent)
            )
            Text(
                text = title,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            style = TextStyle(
                fontSize = 11.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                fontFeatureSettings = "tnum"
            ),
            color = if (selected) accent else palette.ink2,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (!subValue.isNullOrBlank()) {
            Spacer(Modifier.height(3.dp))
            Text(
                text = subValue,
                style = TextStyle(fontSize = 9.5.sp, fontFeatureSettings = "tnum"),
                color = palette.ink3,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        } else {
            Text(
                text = code,
                fontSize = 8.5.sp,
                fontFamily = FontFamily.Monospace,
                color = palette.ink3.copy(alpha = 0.75f),
                maxLines = 1
            )
        }
    }
}
