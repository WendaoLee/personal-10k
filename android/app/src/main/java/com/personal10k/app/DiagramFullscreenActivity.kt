package com.personal10k.app

import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.personal10k.app.data.local.AppDatabase
import com.personal10k.app.data.remote.MobileSnapshotDto
import com.personal10k.app.data.security.CredentialStore
import com.personal10k.app.ui.components.FullStringDiagramCanvas
import com.personal10k.app.ui.screens.Form10KStatementCard
import com.personal10k.app.ui.screens.buildStatementSpec
import com.personal10k.app.ui.theme.LocalP10kPalette
import com.personal10k.app.ui.theme.MoneyFmt
import com.personal10k.app.ui.theme.Personal10KTheme
import com.personal10k.app.ui.theme.resolveIsDark
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

class DiagramFullscreenActivity : ComponentActivity() {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Immersive clean fullscreen (like stock K-line fullscreen view)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.statusBars())
        }

        val creds = CredentialStore(this)
        val initialNode = intent.getStringExtra(EXTRA_SELECTED_NODE)?.takeIf { it.isNotBlank() && it != "ALL" }
        val db = AppDatabase.getInstance(this)
        val snapshotFlow = db.snapshotCacheDao().observe().map { entity ->
            entity?.let { runCatching { json.decodeFromString<MobileSnapshotDto>(it.json) }.getOrNull() }
        }

        setContent {
            val themeMode = remember { creds.getThemeMode() }
            val isDark = resolveIsDark(themeMode)
            var plainTerm by remember { mutableStateOf(creds.isPlainTerm()) }
            var masked by remember { mutableStateOf(creds.isMasked()) }
            val snapshot by snapshotFlow.collectAsState(initial = null)

            DisposableEffect(isDark) {
                enableEdgeToEdge(
                    statusBarStyle = if (isDark) SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    else SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
                    navigationBarStyle = if (isDark) SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    else SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                )
                onDispose {}
            }

            Personal10KTheme(themeMode = themeMode) {
                FullscreenDiagramScreen(
                    snapshot = snapshot,
                    initialNode = initialNode,
                    plainTerm = plainTerm,
                    masked = masked,
                    onToggleTerm = {
                        plainTerm = !plainTerm
                        creds.setPlainTerm(plainTerm)
                    },
                    onToggleMask = {
                        masked = !masked
                        creds.setMasked(masked)
                    },
                    onExit = { finish() }
                )
            }
        }
    }

    companion object {
        private const val EXTRA_SELECTED_NODE = "selected_node"

        fun launch(context: Context, selectedNode: String?) {
            val intent = Intent(context, DiagramFullscreenActivity::class.java).apply {
                if (!selectedNode.isNullOrBlank()) {
                    putExtra(EXTRA_SELECTED_NODE, selectedNode)
                }
            }
            context.startActivity(intent)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FullscreenDiagramScreen(
    snapshot: MobileSnapshotDto?,
    initialNode: String?,
    plainTerm: Boolean,
    masked: Boolean,
    onToggleTerm: () -> Unit,
    onToggleMask: () -> Unit,
    onExit: () -> Unit
) {
    val palette = LocalP10kPalette.current
    val haptic = LocalHapticFeedback.current

    var selectedNode by remember { mutableStateOf(initialNode) }
    var sheetNode by remember { mutableStateOf<String?>(null) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    fun t(std: String, plain: String) = if (plainTerm) plain else std

    if (sheetNode != null && snapshot != null) {
        val spec = buildStatementSpec(sheetNode!!, snapshot, plainTerm)
        ModalBottomSheet(
            onDismissRequest = { sheetNode = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = palette.canvas
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 24.dp)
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

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = palette.canvas
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            // Ultra-clean icon-driven landscape header bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = t("五表勾稽图", "资金流向图"),
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.ink
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (selectedNode != null) {
                        PillLabelAction(
                            icon = Icons.Rounded.TableChart,
                            label = "看明细",
                            highlighted = true,
                            onClick = { sheetNode = selectedNode }
                        )
                    }
                    if (scale != 1f || offsetX != 0f || offsetY != 0f || selectedNode != null) {
                        PillLabelAction(
                            icon = Icons.Rounded.RestartAlt,
                            label = "重置",
                            highlighted = false,
                            onClick = {
                                scale = 1f; offsetX = 0f; offsetY = 0f; selectedNode = null
                            }
                        )
                    }
                    PillLabelAction(
                        icon = Icons.Rounded.Translate,
                        label = if (plainTerm) "白话" else "专业",
                        highlighted = plainTerm,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleTerm()
                        }
                    )
                    CircleIconAction(
                        icon = if (masked) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        contentDescription = if (masked) "显示金额" else "隐藏金额",
                        highlighted = masked,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleMask()
                        }
                    )
                    PillLabelAction(
                        icon = Icons.Rounded.FullscreenExit,
                        label = "退出",
                        highlighted = false,
                        onClick = onExit
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            // Main edge-to-edge pinch-zoomable String Diagram canvas
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(palette.surface)
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val next = (scale * zoom).coerceIn(0.85f, 2.8f)
                            scale = next
                            offsetX = (offsetX + pan.x).coerceIn(-500f, 500f)
                            offsetY = (offsetY + pan.y).coerceIn(-220f, 220f)
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                val snap = snapshot
                if (snap == null) {
                    Text("暂无本地财报数据", style = MaterialTheme.typography.bodyMedium, color = palette.ink3)
                } else {
                    // Aspect-fit 1060 : 272 strictly inside viewport bounds (100% crash-proof!)
                    val availW = (maxWidth - 20.dp).coerceAtLeast(320.dp)
                    val availH = (maxHeight - 16.dp).coerceAtLeast(160.dp)
                    val aspect = 1060f / 272f
                    val fitW = if (availW / availH > aspect) availH * aspect else availW
                    val fitH = fitW / aspect

                    Box(
                        modifier = Modifier.graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offsetX
                            translationY = offsetY
                        }
                    ) {
                        FullStringDiagramCanvas(
                            diagram = snap.diagram,
                            selectedNode = selectedNode,
                            plainTerm = plainTerm,
                            masked = masked,
                            canvasWidth = fitW,
                            canvasHeight = fitH,
                            onSelectNode = { node ->
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedNode = node
                            }
                        )
                    }

                    // Minimal floating formula badge at bottom when a node is focused
                    selectedNode?.let { active ->
                        val d = snap.diagram
                        val summary = when (active) {
                            "IS" -> "${t("营业收入", "工作收入")} ${MoneyFmt.wanShort(d.opRev, masked)} − ${t("成本费用税", "消费与税")} ${MoneyFmt.wanShort(d.totalOutflow, masked)} = ${t("净利润", "净攒")} ${MoneyFmt.wanShort(d.netIncome, masked)}"
                            "CI" -> "${t("净利润", "净攒")} ${MoneyFmt.wanShort(d.netIncome, masked)} + OCI ${MoneyFmt.wanShort(d.ociMtm, masked)} = ${t("综合收益", "总变富")} ${MoneyFmt.wanShort(d.compIncome, masked)}"
                            "NW" -> "${t("期初权益", "期初")} ${MoneyFmt.wan(d.begEquity, masked)} + ${t("综合收益", "变富")} ${MoneyFmt.wanShort(d.compIncome, masked)} = ${MoneyFmt.wan(d.endEquity, masked)}"
                            "CF" -> "${t("期初现金", "期初")} ${MoneyFmt.wan(d.begCash, masked)} → ${t("期末现金", "活钱")} ${MoneyFmt.wan(d.endCash, masked)}"
                            else -> "${t("总资产", "总家底")} ${MoneyFmt.wan(d.totalAssets, masked)} = ${t("总负债", "总欠款")} ${MoneyFmt.wan(d.totalLiab, masked)} + ${t("股东权益", "净身家")} ${MoneyFmt.wan(d.endEquity, masked)}"
                        }
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 8.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(palette.canvas.copy(alpha = 0.92f))
                                .clickable { sheetNode = active }
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = summary,
                                style = TextStyle(fontSize = 11.5.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"),
                                color = palette.ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Icon(Icons.Rounded.TableChart, contentDescription = null, tint = palette.accent, modifier = Modifier.size(15.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PillLabelAction(
    icon: ImageVector,
    label: String,
    highlighted: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalP10kPalette.current
    Row(
        modifier = Modifier
            .height(32.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(if (highlighted) palette.accentSoft else palette.surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (highlighted) palette.accent else palette.ink2,
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = if (highlighted) palette.accent else palette.ink2,
            maxLines = 1
        )
    }
}

@Composable
private fun CircleIconAction(
    icon: ImageVector,
    contentDescription: String,
    highlighted: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalP10kPalette.current
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(if (highlighted) palette.accentSoft else palette.surface)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (highlighted) palette.accent else palette.ink2,
            modifier = Modifier.size(18.dp)
        )
    }
}
