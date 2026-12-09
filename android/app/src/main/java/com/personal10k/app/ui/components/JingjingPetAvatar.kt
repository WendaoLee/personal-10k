package com.personal10k.app.ui.components

import android.content.res.Resources
import android.graphics.BitmapFactory
import java.util.concurrent.ConcurrentHashMap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.personal10k.app.R
import kotlinx.coroutines.delay

enum class JingjingState {
    IDLE,
    THINKING,
    WORKING,
    NEED_INPUT,
    READY,
    BLOCKED,
    RICH
}

private const val SHEET_COLS = 6
private const val SHEET_ROWS = 4
private const val SHEET_FRAMES = SHEET_COLS * SHEET_ROWS

private object JingjingSheetCache {
    private val cache = ConcurrentHashMap<Int, ImageBitmap>()

    fun get(resources: Resources, resId: Int): ImageBitmap? {
        cache[resId]?.let { return it }
        val decoded = runCatching {
            val opts = BitmapFactory.Options().apply { inScaled = false }
            BitmapFactory.decodeResource(resources, resId, opts)?.asImageBitmap()
        }.getOrNull() ?: return null
        cache.putIfAbsent(resId, decoded)
        return cache[resId] ?: decoded
    }
}

/**
 * Animated maid-outfit Jingjing companion powered by 6x4 transparent WebP sprite sheets
 * derived from PC2005-cloud/dsh-pet (MIT License).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun JingjingPetAvatar(
    state: JingjingState,
    size: Dp = 44.dp,
    interactive: Boolean = true,
    allowSleep: Boolean = true,
    contentDescription: String = "鲸鲸",
    onTap: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    var activeSheetRes by remember { mutableIntStateOf(R.drawable.pet_maid_idle) }
    var frameIndex by remember { mutableIntStateOf(0) }
    var pokeNonce by remember { mutableIntStateOf(0) }
    var isWaving by remember { mutableStateOf(false) }

    LaunchedEffect(state, pokeNonce) {
        when (state) {
            JingjingState.THINKING -> {
                isWaving = false
                activeSheetRes = R.drawable.pet_maid_think
                var idx = 0
                while (true) {
                    frameIndex = idx % SHEET_FRAMES
                    idx++
                    delay(145L)
                }
            }

            JingjingState.WORKING -> {
                isWaving = false
                activeSheetRes = R.drawable.pet_maid_busy
                var idx = 0
                while (true) {
                    frameIndex = idx % SHEET_FRAMES
                    idx++
                    delay(130L)
                }
            }

            JingjingState.NEED_INPUT -> {
                isWaving = false
                activeSheetRes = R.drawable.pet_maid_wait
                var idx = 0
                while (true) {
                    frameIndex = idx % SHEET_FRAMES
                    idx++
                    delay(150L)
                }
            }

            JingjingState.READY -> {
                isWaving = false
                activeSheetRes = R.drawable.pet_maid_ready
                var idx = 0
                while (true) {
                    frameIndex = idx % SHEET_FRAMES
                    idx++
                    delay(115L)
                }
            }

            JingjingState.BLOCKED -> {
                isWaving = false
                activeSheetRes = R.drawable.pet_maid_blocked
                var idx = 0
                while (true) {
                    frameIndex = idx % SHEET_FRAMES
                    idx++
                    delay(150L)
                }
            }

            JingjingState.RICH -> {
                isWaving = false
                activeSheetRes = R.drawable.pet_maid_rich
                var idx = 0
                while (true) {
                    frameIndex = idx % SHEET_FRAMES
                    idx++
                    delay(145L)
                }
            }

            JingjingState.IDLE -> {
                if (pokeNonce > 0) {
                    isWaving = true
                    activeSheetRes = R.drawable.pet_maid_wave
                    for (f in 0 until SHEET_FRAMES) {
                        frameIndex = f
                        delay(110L)
                    }
                    isWaving = false
                }

                // Gentle breathing & blinking ping-pong loop, then nap after 45s idle
                activeSheetRes = R.drawable.pet_maid_idle
                var elapsedMs = 0L
                val sleepAfterMs = 45_000L
                var step = 0
                val cycle = (0 until SHEET_FRAMES).toList() + (SHEET_FRAMES - 2 downTo 1).toList()
                while (!allowSleep || elapsedMs < sleepAfterMs) {
                    frameIndex = cycle[step % cycle.size]
                    step++
                    delay(165L)
                    if (allowSleep) elapsedMs += 165L
                }

                activeSheetRes = R.drawable.pet_maid_sleep
                var sleepStep = 0
                while (true) {
                    frameIndex = cycle[sleepStep % cycle.size]
                    sleepStep++
                    delay(175L)
                }
            }
        }
    }

    val sheetBitmap: ImageBitmap? = remember(activeSheetRes) {
        JingjingSheetCache.get(context.resources, activeSheetRes)
    }

    Box(
        modifier = modifier
            .size(size)
            .semantics { this.contentDescription = contentDescription }
            .then(
                if (interactive) {
                    Modifier.combinedClickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (state == JingjingState.IDLE && !isWaving) {
                                pokeNonce += 1
                            }
                            onTap?.invoke()
                        },
                        onLongClick = onLongClick?.let { cb ->
                            {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                cb()
                            }
                        }
                    )
                } else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        if (sheetBitmap != null) {
            val cellW = sheetBitmap.width / SHEET_COLS
            val cellH = sheetBitmap.height / SHEET_ROWS
            val clamped = frameIndex.coerceIn(0, SHEET_FRAMES - 1)
            val col = clamped % SHEET_COLS
            val row = clamped / SHEET_COLS

            Canvas(modifier = Modifier.fillMaxSize()) {
                val dstW = this.size.width.toInt().coerceAtLeast(1)
                val dstH = this.size.height.toInt().coerceAtLeast(1)
                drawImage(
                    image = sheetBitmap,
                    srcOffset = IntOffset(col * cellW, row * cellH),
                    srcSize = IntSize(cellW, cellH),
                    dstOffset = IntOffset.Zero,
                    dstSize = IntSize(dstW, dstH),
                    filterQuality = FilterQuality.High
                )
            }
        }
    }
}
