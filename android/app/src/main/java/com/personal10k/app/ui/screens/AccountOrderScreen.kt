package com.personal10k.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.personal10k.app.data.local.AccountCacheEntity
import com.personal10k.app.ui.theme.AccountBadge
import com.personal10k.app.ui.theme.LocalP10kPalette
import com.personal10k.app.ui.theme.MoneyFmt
import kotlinx.coroutines.launch

/**
 * Fullscreen iOS-style drag-and-drop account ordering screen.
 * Account at index 0 automatically becomes the default pre-selected account in RecordScreen.
 */
@Composable
fun AccountOrderScreen(
    accounts: List<AccountCacheEntity>,
    accountOrder: List<String>,
    masked: Boolean,
    onSaveOrder: (List<String>) -> Unit,
    onResetOrder: () -> Unit,
    onBack: () -> Unit
) {
    val palette = LocalP10kPalette.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    val baseAccounts = remember(accounts) {
        accounts.filter {
            it.row in setOf("A_CASH", "A_MMF", "L_CC", "L_PAYABLE", "A_SHORT_INV", "A_EQUITY")
        }
    }

    val workingList = remember { mutableStateListOf<AccountCacheEntity>() }

    LaunchedEffect(baseAccounts, accountOrder) {
        val sorted = if (accountOrder.isEmpty()) {
            baseAccounts
        } else {
            val rank = accountOrder.withIndex().associate { it.value to it.index }
            baseAccounts.sortedWith(compareBy<AccountCacheEntity> { rank[it.account] ?: Int.MAX_VALUE })
        }
        if (workingList.map { it.account } != sorted.map { it.account }) {
            workingList.clear()
            workingList.addAll(sorted)
        }
    }

    var draggingKey by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val fallbackRowHeightPx = with(density) { 64.dp.toPx() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas)
    ) {
        // Clean iOS Fullscreen Navigation Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.canvas)
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(palette.surface)
                        .clickable {
                            onSaveOrder(workingList.map { it.account })
                            onBack()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "返回",
                        tint = palette.ink,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Text(
                    text = "账户默认顺序",
                    style = MaterialTheme.typography.titleLarge,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.ink
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (accountOrder.isNotEmpty()) {
                    TextButton(onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onResetOrder()
                    }) {
                        Text("恢复默认", color = palette.ink2)
                    }
                }
                TextButton(onClick = {
                    onSaveOrder(workingList.map { it.account })
                    onBack()
                }) {
                    Text("完成", fontWeight = FontWeight.SemiBold, color = palette.accent)
                }
            }
        }

        HorizontalDivider(thickness = 0.5.dp, color = palette.border)

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "order_hint") {
                Text(
                    text = "按住右侧把手上下拖动排序；排在第一位的账户会在记账时默认选中。",
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp,
                    color = palette.ink2,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                )
            }
            itemsIndexed(workingList, key = { _, item -> item.account }) { idx, acc ->
                val isDragging = draggingKey == acc.account
                val cleanName = acc.name.substringBefore("（").substringBefore("(").trim().ifEmpty { acc.name }
                val shape = RoundedCornerShape(16.dp)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .zIndex(if (isDragging) 10f else 0f)
                        .graphicsLayer {
                            translationY = if (isDragging) dragOffsetY else 0f
                            scaleX = if (isDragging) 1.025f else 1f
                            scaleY = if (isDragging) 1.025f else 1f
                        }
                        .then(
                            if (isDragging) {
                                Modifier.shadow(14.dp, shape, spotColor = Color.Black.copy(alpha = 0.22f))
                            } else if (!palette.isDark) {
                                Modifier.shadow(1.dp, shape, spotColor = Color.Black.copy(alpha = 0.04f))
                            } else Modifier
                        )
                        .clip(shape)
                        .background(if (isDragging) palette.surfaceAlt else palette.surface)
                        .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AccountBadge(
                        account = acc.account,
                        name = acc.name,
                        row = acc.row,
                        size = 36.dp,
                        cornerRadius = 10.dp
                    )

                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = cleanName,
                                fontSize = 15.sp,
                                fontWeight = if (idx == 0) FontWeight.SemiBold else FontWeight.Medium,
                                color = palette.ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (idx == 0) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(palette.accentSoft)
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "记账默认",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = palette.accent
                                    )
                                }
                            }
                        }
                    }

                    Text(
                        text = MoneyFmt.amount(acc.balance, masked),
                        style = TextStyle(
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                            fontFeatureSettings = "tnum"
                        ),
                        color = palette.ink2
                    )

                    // Tactile Drag Handle (instant drag, zero conflict with list scrolling)
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .pointerInput(acc.account) {
                                detectDragGestures(
                                    onDragStart = {
                                        draggingKey = acc.account
                                        dragOffsetY = 0f
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    },
                                    onDragEnd = {
                                        draggingKey = null
                                        dragOffsetY = 0f
                                        onSaveOrder(workingList.map { it.account })
                                    },
                                    onDragCancel = {
                                        draggingKey = null
                                        dragOffsetY = 0f
                                        onSaveOrder(workingList.map { it.account })
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        val activeKey = draggingKey ?: return@detectDragGestures
                                        dragOffsetY += dragAmount.y

                                        val curIdx = workingList.indexOfFirst { it.account == activeKey }
                                        if (curIdx == -1) return@detectDragGestures

                                        val visibleInfo = listState.layoutInfo.visibleItemsInfo
                                        val itemInfo = visibleInfo.firstOrNull { it.key == activeKey }
                                        val rowStepPx = (itemInfo?.size?.toFloat() ?: fallbackRowHeightPx) +
                                            with(density) { 8.dp.toPx() }

                                        var idxNow = curIdx
                                        while (dragOffsetY > rowStepPx * 0.55f && idxNow < workingList.lastIndex) {
                                            val moved = workingList.removeAt(idxNow)
                                            workingList.add(idxNow + 1, moved)
                                            idxNow += 1
                                            dragOffsetY -= rowStepPx
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        while (dragOffsetY < -rowStepPx * 0.55f && idxNow > 0) {
                                            val moved = workingList.removeAt(idxNow)
                                            workingList.add(idxNow - 1, moved)
                                            idxNow -= 1
                                            dragOffsetY += rowStepPx
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }

                                        // Gentle edge auto-scroll when dragging near viewport top/bottom
                                        if (itemInfo != null) {
                                            val topEdge = listState.layoutInfo.viewportStartOffset + 90
                                            val bottomEdge = listState.layoutInfo.viewportEndOffset - 90
                                            val draggedCenter = itemInfo.offset + dragOffsetY + itemInfo.size / 2f
                                            if (draggedCenter > bottomEdge && dragAmount.y > 0f) {
                                                scope.launch { listState.scrollBy(22f) }
                                            } else if (draggedCenter < topEdge && dragAmount.y < 0f) {
                                                scope.launch { listState.scrollBy(-22f) }
                                            }
                                        }
                                    }
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DragHandle,
                            contentDescription = "按住拖动排序",
                            tint = if (isDragging) palette.accent else palette.ink3,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            item(key = "bottom_pad") { Spacer(Modifier.height(20.dp)) }
        }
    }
}
