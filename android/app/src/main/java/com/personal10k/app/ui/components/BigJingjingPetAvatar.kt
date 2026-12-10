package com.personal10k.app.ui.components

import android.content.res.Resources
import android.graphics.BitmapFactory
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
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
import com.personal10k.app.ui.theme.LocalP10kPalette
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
 * Framed inside a Muse-style porcelain-white / soft-sky circular medallion by default.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BigJingjingPetAvatar(
    state: JingjingState,
    size: Dp = 64.dp,
    interactive: Boolean = true,
    allowSleep: Boolean = true,
    framed: Boolean = true,
    showActiveRing: Boolean = false,
    contentDescription: String = "大鲸鲸",
    onTap: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val palette = LocalP10kPalette.current

    var activeSheetRes by remember { mutableIntStateOf(R.drawable.big_pet_idle) }
    var frameIndex by remember { mutableIntStateOf(0) }
    var pokeNonce by remember { mutableIntStateOf(0) }
    var isWaving by remember { mutableStateOf(false) }

    val motionTransition = rememberInfiniteTransition(label = "big_jingjing_motion")
    val breatheOffsetY by motionTransition.animateFloat(
        initialValue = 0f,
        targetValue = -1.8f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1550, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "big_breathe_y"
    )
    val ringRotation by motionTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "big_ring_rot"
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
    val outerPad = if (framed && size >= 48.dp) 3.dp else if (framed) 1.5.dp else 0.dp
    val rimWidth = if (size >= 56.dp) 2.2.dp else 1.2.dp
    val shadowElev = when {
        !framed || palette.isDark -> 0.dp
        size >= 56.dp -> 7.dp
        else -> 2.dp
    }

    val medallionBg = remember(palette.isDark) {
        if (palette.isDark) {
            Brush.radialGradient(
                colors = listOf(Color(0xFF28354D), Color(0xFF1C2538), Color(0xFF131A29))
            )
        } else {
            Brush.radialGradient(
                colors = listOf(Color(0xFFFFFFFF), Color(0xFFEEF5FF), Color(0xFFDBEAFE))
            )
        }
    }
    val rimColor = if (palette.isDark) Color(0xFF2B364C) else Color.White
    val calmRingColor = if (palette.isDark) palette.accent.copy(alpha = 0.34f) else palette.accent.copy(alpha = 0.22f)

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
        if (framed) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokePx = if (showActiveRing) 2.2.dp.toPx() else 1.1.dp.toPx()
                val radius = (this.size.minDimension - strokePx) / 2f
                if (showActiveRing) {
                    rotate(degrees = ringRotation) {
                        drawCircle(
                            brush = Brush.sweepGradient(
                                0.0f to palette.accent.copy(alpha = 0.08f),
                                0.28f to palette.accent,
                                0.52f to Color(0xFF38BDF8),
                                0.78f to palette.accent.copy(alpha = 0.08f),
                                1.0f to palette.accent.copy(alpha = 0.08f)
                            ),
                            radius = radius,
                            center = Offset(this.size.width / 2f, this.size.height / 2f),
                            style = Stroke(width = strokePx)
                        )
                    }
                } else if (size >= 44.dp) {
                    drawCircle(
                        color = calmRingColor,
                        radius = radius,
                        center = Offset(this.size.width / 2f, this.size.height / 2f),
                        style = Stroke(width = strokePx)
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(outerPad)
                .then(
                    if (framed) {
                        Modifier
                            .shadow(
                                elevation = shadowElev,
                                shape = CircleShape,
                                spotColor = palette.accent.copy(alpha = 0.28f),
                                ambientColor = palette.accent.copy(alpha = 0.14f)
                            )
                            .clip(CircleShape)
                            .background(medallionBg)
                            .border(rimWidth, rimColor, CircleShape)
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
                            if (framed) {
                                scaleX = 1.09f
                                scaleY = 1.09f
                                translationY = (this.size.height * 0.075f) + (if (applyBreath) breatheOffsetY else 0f)
                            } else if (applyBreath) {
                                translationY = breatheOffsetY
                            }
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
}
