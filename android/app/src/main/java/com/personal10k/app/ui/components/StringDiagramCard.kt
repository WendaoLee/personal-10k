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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.TableChart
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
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
 * Full 1:1 Desktop-Fidelity 4-Stage String Diagram Card.
 * Icon-only minimalist Apple controls; fullscreen launches dedicated Landscape Activity (zero crash).
 */
@Composable
fun StringDiagramCard(
    diagram: MobileDiagramDto,
    selectedNode: String?,
    plainTerm: Boolean,
    masked: Boolean,
    onSelectNode: (String?) -> Unit,
    onOpenFullStatement: (String) -> Unit,
    onLaunchLandscape: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalP10kPalette.current
    val haptic = LocalHapticFeedback.current
    val active = selectedNode?.takeIf { it != "ALL" }
    val scrollState = rememberScrollState()

    fun t(std: String, plain: String) = if (plainTerm) plain else std

    AppleCard(modifier = modifier, cornerRadius = 22.dp, padding = 16.dp) {
        // Minimalist Apple Header with crisp Icon-Only Actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "String Diagram",
                    style = MaterialTheme.typography.titleMedium,
                    fontSize = 15.5.sp,
                    color = palette.ink
                )
                Text(
                    text = diagram.periodLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.ink3
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (active != null) {
                    SmallIconPill(
                        icon = Icons.Rounded.RestartAlt,
                        contentDescription = "重置节点选择",
                        highlighted = false,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectNode(null)
                        }
                    )
                    SmallIconPill(
                        icon = Icons.Rounded.TableChart,
                        contentDescription = "展开 10-K 报表",
                        highlighted = true,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onOpenFullStatement(active)
                        }
                    )
                }
                SmallIconPill(
                    icon = Icons.Rounded.Fullscreen,
                    contentDescription = "横屏全屏查看",
                    highlighted = false,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onLaunchLandscape()
                    }
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // Full 840dp wide un-compressed String Diagram in smooth horizontal scroll viewport
        Box(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(scrollState)
            ) {
                FullStringDiagramCanvas(
                    diagram = diagram,
                    selectedNode = active,
                    plainTerm = plainTerm,
                    masked = masked,
                    canvasWidth = 840.dp,
                    canvasHeight = 232.dp,
                    onSelectNode = { node ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectNode(node)
                    }
                )
            }

            // Subtle right-edge fade cue indicating horizontal scrollability
            if (scrollState.value < scrollState.maxValue - 12) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .width(24.dp)
                        .height(232.dp)
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color.Transparent, palette.surface.copy(alpha = 0.92f))
                            )
                        )
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        // Minimalist 3-dot legend
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LegendDot(palette.accent, "流入")
            LegendDot(palette.positive, "流出")
            LegendDot(palette.negative, t("费用与税", "消费流出"))
        }
    }
}

@Composable
private fun SmallIconPill(
    icon: ImageVector,
    contentDescription: String,
    highlighted: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalP10kPalette.current
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(if (highlighted) palette.accentSoft else palette.canvas)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (highlighted) palette.accent else palette.ink2,
            modifier = Modifier.size(17.dp)
        )
    }
}

/**
 * Exact 1060 x 272 proportional rendering of the Web `string-diagram-viz` L0 SVG,
 * reused identically by both portrait scrollable card and landscape fullscreen Activity.
 */
@Composable
fun FullStringDiagramCanvas(
    diagram: MobileDiagramDto,
    selectedNode: String?,
    plainTerm: Boolean,
    masked: Boolean,
    canvasWidth: Dp,
    canvasHeight: Dp,
    onSelectNode: (String?) -> Unit
) {
    val palette = LocalP10kPalette.current
    val active = selectedNode?.takeIf { it != "ALL" }
    fun t(std: String, plain: String) = if (plainTerm) plain else std

    fun wireRole(wire: String): String {
        if (active == null) return if (wire == "W_EXP") "idle_stop" else "idle"
        return when (active) {
            "IS" -> when (wire) {
                "W_OPREV", "W_FINREV" -> "in"
                "W_EXP" -> "stop"
                "W_NI_STEM", "W_NI_CI", "W_NI_CF" -> "out"
                else -> "dim"
            }
            "CI" -> when (wire) {
                "W_OCI", "W_NI_STEM", "W_NI_CI" -> "in"
                "W_CI2NW" -> "out"
                else -> "dim"
            }
            "NW" -> when (wire) {
                "W_OPEN_NW", "W_CI2NW" -> "in"
                "W_NW_BS" -> "out"
                else -> "dim"
            }
            "CF" -> when (wire) {
                "W_OPEN_C", "W_NI_STEM", "W_NI_CF" -> "in"
                "W_C_BS", "W_INV_BS" -> "out"
                else -> "dim"
            }
            "BS" -> when (wire) {
                "W_NW_BS", "W_C_BS", "W_INV_BS", "W_OTHER" -> "in"
                else -> "dim"
            }
            else -> "idle"
        }
    }

    fun wireColor(role: String): Color = when (role) {
        "in" -> palette.accent
        "out" -> palette.positive
        "stop" -> palette.negative
        "idle_stop" -> palette.negative.copy(alpha = 0.50f)
        "dim" -> palette.ink3.copy(alpha = 0.16f)
        else -> if (palette.isDark) Color(0xFF636368) else Color(0xFFA0A0A8)
    }

    fun wireWidthDp(role: String): Dp = when (role) {
        "in", "out", "stop" -> 2.1.dp
        "dim" -> 1.1.dp
        else -> 1.45.dp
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
            "BS" -> nodeId in setOf("NW", "CF")
            else -> false
        }
    }

    fun dx(x: Float): Dp = canvasWidth * (x / 1060f)
    fun dy(y: Float): Dp = canvasHeight * (y / 272f)

    Box(modifier = Modifier.width(canvasWidth).height(canvasHeight)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val sx = size.width / 1060f
            val sy = size.height / 272f
            fun px(x: Float) = x * sx
            fun py(y: Float) = y * sy
            val dash = PathEffect.dashPathEffect(floatArrayOf(7f, 6f), 0f)

            fun drawWire(id: String, dashed: Boolean = false, build: Path.() -> Unit) {
                val role = wireRole(id)
                drawPath(
                    path = Path().apply(build),
                    color = wireColor(role),
                    style = Stroke(
                        width = wireWidthDp(role).toPx(),
                        cap = StrokeCap.Round,
                        pathEffect = if (dashed) dash else null
                    )
                )
            }

            drawWire("W_OPEN_NW") {
                moveTo(px(16f), py(24f))
                lineTo(px(584f), py(24f))
                cubicTo(px(614f), py(24f), px(614f), py(52f), px(644f), py(52f))
            }
            drawWire("W_OCI") {
                moveTo(px(16f), py(64f))
                lineTo(px(410f), py(64f))
            }
            drawWire("W_OPREV") {
                moveTo(px(16f), py(118f))
                lineTo(px(140f), py(118f))
            }
            drawWire("W_FINREV") {
                moveTo(px(16f), py(146f))
                lineTo(px(140f), py(146f))
            }
            drawWire("W_EXP", dashed = true) {
                moveTo(px(280f), py(152f))
                cubicTo(px(296f), py(152f), px(296f), py(180f), px(312f), py(180f))
            }
            val stopCol = wireColor(wireRole("W_EXP"))
            val gStroke = 1.5.dp.toPx()
            drawLine(stopCol, Offset(px(315f), py(173f)), Offset(px(315f), py(187f)), gStroke, StrokeCap.Round)
            drawLine(stopCol, Offset(px(319f), py(175.5f)), Offset(px(319f), py(184.5f)), gStroke, StrokeCap.Round)
            drawLine(stopCol, Offset(px(323f), py(178f)), Offset(px(323f), py(182f)), gStroke, StrokeCap.Round)

            drawWire("W_NI_STEM") {
                moveTo(px(280f), py(124f))
                lineTo(px(362f), py(124f))
            }
            drawWire("W_NI_CI") {
                moveTo(px(362f), py(124f))
                cubicTo(px(386f), py(124f), px(386f), py(88f), px(410f), py(88f))
            }
            drawWire("W_NI_CF") {
                moveTo(px(362f), py(124f))
                cubicTo(px(398f), py(124f), px(412f), py(148f), px(444f), py(148f))
                lineTo(px(578f), py(148f))
                cubicTo(px(612f), py(148f), px(612f), py(182f), px(644f), py(182f))
            }
            val niRole = wireRole("W_NI_STEM")
            drawCircle(
                color = wireColor(niRole),
                radius = if (niRole == "in" || niRole == "out") 3.8.dp.toPx() else 2.8.dp.toPx(),
                center = Offset(px(362f), py(124f))
            )

            drawWire("W_CI2NW") {
                moveTo(px(550f), py(76f))
                lineTo(px(644f), py(76f))
            }
            drawWire("W_OPEN_C") {
                moveTo(px(16f), py(210f))
                lineTo(px(644f), py(210f))
            }
            drawWire("W_OTHER") {
                moveTo(px(16f), py(248f))
                lineTo(px(826f), py(248f))
                cubicTo(px(860f), py(248f), px(860f), py(164f), px(890f), py(164f))
            }
            drawWire("W_NW_BS") {
                moveTo(px(796f), py(64f))
                cubicTo(px(844f), py(64f), px(844f), py(114f), px(890f), py(114f))
            }
            drawWire("W_C_BS") {
                moveTo(px(796f), py(182f))
                cubicTo(px(844f), py(182f), px(844f), py(134f), px(890f), py(134f))
            }
            drawWire("W_INV_BS") {
                moveTo(px(796f), py(210f))
                cubicTo(px(846f), py(210f), px(848f), py(150f), px(890f), py(150f))
            }
        }

        val ociSign = if (masked || diagram.ociMtm < 0) "" else "+"
        WireLabel("${t("期初股东权益", "期初净身家")} ${MoneyFmt.wan(diagram.begEquity, masked)}", wireColor(wireRole("W_OPEN_NW")), dx(18f), dy(4f))
        WireLabel("${t("其他综合收益 OCI", "未卖出浮盈")} $ociSign${MoneyFmt.wanShort(diagram.ociMtm, masked)}", wireColor(wireRole("W_OCI")), dx(18f), dy(44f))
        WireLabel("${t("营业收入", "工作收入")} ${MoneyFmt.wanShort(diagram.opRev, masked)}", wireColor(wireRole("W_OPREV")), dx(18f), dy(98f))
        WireLabel("${t("其他收益", "理财利息")} ${MoneyFmt.wanShort(diagram.finRev, masked)}", wireColor(wireRole("W_FINREV")), dx(18f), dy(127f))
        WireLabel("${t("成本费用与税", "消费与税")} ${MoneyFmt.wanShort(diagram.totalOutflow, masked)}", wireColor(wireRole("W_EXP")), dx(330f), dy(170f))
        WireLabel("${t("净利润", "净攒")} ${MoneyFmt.wanShort(diagram.netIncome, masked)}", wireColor(wireRole("W_NI_STEM")), dx(286f), dy(102f))
        WireLabel("${t("综合收益", "总变富")} ${MoneyFmt.wanShort(diagram.compIncome, masked)}", wireColor(wireRole("W_CI2NW")), dx(552f), dy(54f))
        WireLabel("期初现金 ${MoneyFmt.wan(diagram.begCash, masked)}", wireColor(wireRole("W_OPEN_C")), dx(18f), dy(190f))
        WireLabel(t("期初非现金资产与负债", "期初股票/保险/欠款"), wireColor(wireRole("W_OTHER")), dx(18f), dy(228f))
        WireLabel("${t("股东权益", "净身家")} ${MoneyFmt.wan(diagram.endEquity, masked)}", wireColor(wireRole("W_NW_BS")), dx(800f), dy(36f))
        WireLabel("期末现金 ${MoneyFmt.wan(diagram.endCash, masked)}", wireColor(wireRole("W_C_BS")), dx(796f), dy(164f))
        WireLabel("${t("投资与偿债", "理财还债")} ${MoneyFmt.wanShort(diagram.nonCashDelta, masked)}", wireColor(wireRole("W_INV_BS")), dx(792f), dy(215f))

        DiagramNodeBox(
            title = t("利润表", "收支表"),
            subtitle = "${MoneyFmt.wanShort(diagram.netIncome, masked)} · IS",
            accent = nodeAccent("IS"),
            selected = active == "IS",
            dimmed = !nodeConnected("IS"),
            onClick = { onSelectNode(if (active == "IS") null else "IS") },
            modifier = Modifier.offset(x = dx(144f), y = dy(100f)).width(dx(132f)).height(dy(66f))
        )
        DiagramNodeBox(
            title = t("综合收益表", "总盈亏表"),
            subtitle = "${MoneyFmt.wanShort(diagram.compIncome, masked)} · CI",
            accent = nodeAccent("CI"),
            selected = active == "CI",
            dimmed = !nodeConnected("CI"),
            onClick = { onSelectNode(if (active == "CI") null else "CI") },
            modifier = Modifier.offset(x = dx(414f), y = dy(46f)).width(dx(132f)).height(dy(60f))
        )
        DiagramNodeBox(
            title = t("股东权益表", "净资产变动"),
            subtitle = "${MoneyFmt.wan(diagram.endEquity, masked)} · EQ",
            accent = nodeAccent("NW"),
            selected = active == "NW",
            dimmed = !nodeConnected("NW"),
            onClick = { onSelectNode(if (active == "NW") null else "NW") },
            modifier = Modifier.offset(x = dx(648f), y = dy(32f)).width(dx(144f)).height(dy(66f))
        )
        DiagramNodeBox(
            title = t("现金流量表", "现金流水"),
            subtitle = "${MoneyFmt.wan(diagram.endCash, masked)} · CF",
            accent = nodeAccent("CF"),
            selected = active == "CF",
            dimmed = !nodeConnected("CF"),
            onClick = { onSelectNode(if (active == "CF") null else "CF") },
            modifier = Modifier.offset(x = dx(648f), y = dy(162f)).width(dx(144f)).height(dy(66f))
        )
        DiagramNodeBox(
            title = t("资产负债表", "家底快照"),
            subtitle = "${t("总资产", "家底")} ${MoneyFmt.wan(diagram.totalAssets, masked)}",
            accent = nodeAccent("BS"),
            selected = active == "BS",
            dimmed = !nodeConnected("BS"),
            onClick = { onSelectNode(if (active == "BS") null else "BS") },
            modifier = Modifier.offset(x = dx(894f), y = dy(96f)).width(dx(148f)).height(dy(80f))
        )
    }
}

@Composable
private fun WireLabel(text: String, color: Color, x: Dp, y: Dp) {
    Text(
        text = text,
        style = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"),
        color = color,
        maxLines = 1,
        modifier = Modifier.offset(x = x, y = y)
    )
}

@Composable
private fun DiagramNodeBox(
    title: String,
    subtitle: String,
    accent: Color,
    selected: Boolean,
    dimmed: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalP10kPalette.current
    val shape = RoundedCornerShape(12.dp)

    val scale by animateFloatAsState(
        targetValue = if (selected) 1.04f else 1f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMedium),
        label = "fullNodeScale"
    )
    val bg by animateColorAsState(
        targetValue = when {
            selected -> accent.copy(alpha = if (palette.isDark) 0.26f else 0.12f)
            else -> if (palette.isDark) Color(0xFF262629) else Color(0xFFFFFFFF)
        },
        animationSpec = tween(160),
        label = "fullNodeBg"
    )
    val borderCol by animateColorAsState(
        targetValue = if (selected) accent else palette.border,
        animationSpec = tween(160),
        label = "fullNodeBorder"
    )

    Column(
        modifier = modifier
            .scale(scale)
            .alpha(if (dimmed) 0.34f else 1f)
            .then(
                if (!palette.isDark) {
                    Modifier.shadow(if (selected) 5.dp else 1.5.dp, shape, spotColor = if (selected) accent.copy(alpha = 0.25f) else Color.Black.copy(alpha = 0.08f))
                } else Modifier
            )
            .clip(shape)
            .background(bg)
            .border(if (selected) 1.6.dp else 0.9.dp, borderCol, shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = title,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) accent else palette.ink,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = subtitle,
            style = TextStyle(fontSize = 9.5.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"),
            color = if (selected) accent else palette.ink2,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    val palette = LocalP10kPalette.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(color))
        Text(label, fontSize = 10.5.sp, color = palette.ink3)
    }
}
