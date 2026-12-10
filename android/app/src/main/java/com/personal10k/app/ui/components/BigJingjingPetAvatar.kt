package com.personal10k.app.ui.components

import android.content.res.Resources
import android.graphics.BitmapFactory
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.graphics.graphicsLayer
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
import java.util.concurrent.ConcurrentHashMap

private const val BIG_SHEET_COLS = 2
private const val BIG_SHEET_ROWS = 2
private const val BIG_SHEET_FRAMES = BIG_SHEET_COLS * BIG_SHEET_ROWS

private object BigJingjingSheetCache {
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
 * Animated adult Big Jingjing companion powered by 2x2 transparent WebP sprite sheets
 * matching her official 3-view character sheet across idle/think/busy/wave/sleep/blocked states.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BigJingjingPetAvatar(
    state: JingjingState,
    size: Dp = 64.dp,
    interactive: Boolean = true,
    allowSleep: Boolean = true,
    contentDescription: String = "大鲸鲸",
    onTap: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    var activeSheetRes by remember { mutableIntStateOf(R.drawable.big_pet_idle) }
    var frameIndex by remember { mutableIntStateOf(0) }
    var pokeNonce by remember { mutableIntStateOf(0) }
    var isWaving by remember { mutableStateOf(false) }

    val breatheTransition = rememberInfiniteTransition(label = "big_jingjing_breathe")
    val breatheOffsetY by breatheTransition.animateFloat(
        initialValue = 0f,
        targetValue = -2.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "big_breathe_y"
    )

    LaunchedEffect(state, pokeNonce) {
        when (state) {
            JingjingState.THINKING -> {
                isWaving = false
                activeSheetRes = R.drawable.big_pet_think
                val seq = intArrayOf(0, 1, 2, 3, 1, 0)
                var step = 0
                while (true) {
                    frameIndex = seq[step % seq.size]
                    step++
                    delay(420L)
                }
            }

            JingjingState.WORKING -> {
                isWaving = false
                activeSheetRes = R.drawable.big_pet_busy
                val seq = intArrayOf(0, 1, 0, 1, 2, 3, 3)
                var step = 0
                while (true) {
                    frameIndex = seq[step % seq.size]
                    step++
                    delay(380L)
                }
            }

            JingjingState.NEED_INPUT, JingjingState.READY, JingjingState.RICH -> {
                isWaving = false
                activeSheetRes = R.drawable.big_pet_wave
                val seq = intArrayOf(0, 1, 2, 3, 1, 2, 0)
                var step = 0
                while (true) {
                    frameIndex = seq[step % seq.size]
                    step++
                    delay(280L)
                }
            }

            JingjingState.BLOCKED -> {
                isWaving = false
                activeSheetRes = R.drawable.big_pet_blocked
                val seq = intArrayOf(0, 1, 2, 3, 2, 3)
                var step = 0
                while (true) {
                    frameIndex = seq[step % seq.size]
                    step++
                    delay(420L)
                }
            }

            JingjingState.IDLE -> {
                if (pokeNonce > 0) {
                    isWaving = true
                    activeSheetRes = R.drawable.big_pet_wave
                    val waveSeq = intArrayOf(0, 1, 2, 3, 1, 2, 0)
                    for (f in waveSeq) {
                        frameIndex = f
                        delay(240L)
                    }
                    isWaving = false
                }

                activeSheetRes = R.drawable.big_pet_idle
                var elapsedMs = 0L
                val sleepAfterMs = 45_000L
                val blinkSeq = intArrayOf(0, 0, 0, 0, 0, 0, 1, 2, 1, 3, 3, 3, 0)
                var step = 0
                while (!allowSleep || elapsedMs < sleepAfterMs) {
                    frameIndex = blinkSeq[step % blinkSeq.size]
                    step++
                    delay(220L)
                    if (allowSleep) elapsedMs += 220L
                }

                activeSheetRes = R.drawable.big_pet_sleep
                var sleepStep = 0
                while (true) {
                    frameIndex = sleepStep % BIG_SHEET_FRAMES
                    sleepStep++
                    delay(560L)
                }
            }
        }
    }

    val sheetBitmap: ImageBitmap? = remember(activeSheetRes) {
        BigJingjingSheetCache.get(context.resources, activeSheetRes)
    }

    val applyBreath = state == JingjingState.IDLE || state == JingjingState.THINKING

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
            val cellW = sheetBitmap.width / BIG_SHEET_COLS
            val cellH = sheetBitmap.height / BIG_SHEET_ROWS
            val clamped = frameIndex.coerceIn(0, BIG_SHEET_FRAMES - 1)
            val col = clamped % BIG_SHEET_COLS
            val row = clamped / BIG_SHEET_COLS

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        if (applyBreath) translationY = breatheOffsetY
                    }
            ) {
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
