package com.personal10k.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.personal10k.app.R
import kotlinx.coroutines.delay

enum class JingjingState {
    IDLE,
    WORKING,
    NEED_INPUT,
    READY,
    BLOCKED
}

/**
 * Animated Jingjing companion widget inspired by Muse & dsh-whale-pet (CC BY 4.0).
 * - IDLE: gentle breathing + natural blink + sleepy/asleep after inactivity; tap to wave.
 * - WORKING: animated laptop work loop while thinking / calling tools / transcribing / OCR.
 * - NEED_INPUT: expectant pose while listening to voice or waiting for draft confirmation.
 * - READY: joyful celebratory bounce after finishing a reply or committing entries.
 * - BLOCKED: pouty blocked pose when API key is missing or an error occurs.
 */
@Composable
fun JingjingPetAvatar(
    state: JingjingState,
    size: Dp = 44.dp,
    interactive: Boolean = true,
    contentDescription: String = "鲸鲸",
    onTap: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    var frameRes by remember { mutableIntStateOf(R.drawable.jingjing_idle_awake) }
    var pokeNonce by remember { mutableIntStateOf(0) }
    var isAsleep by remember { mutableStateOf(false) }

    LaunchedEffect(state, pokeNonce) {
        when (state) {
            JingjingState.WORKING -> {
                isAsleep = false
                val frames = intArrayOf(
                    R.drawable.jingjing_work_0,
                    R.drawable.jingjing_work_1,
                    R.drawable.jingjing_work_2,
                    R.drawable.jingjing_work_3
                )
                var idx = 0
                while (true) {
                    frameRes = frames[idx % frames.size]
                    idx++
                    delay(210L)
                }
            }

            JingjingState.NEED_INPUT -> {
                isAsleep = false
                frameRes = R.drawable.jingjing_need_input
            }

            JingjingState.READY -> {
                isAsleep = false
                val frames = intArrayOf(
                    R.drawable.jingjing_ready_0,
                    R.drawable.jingjing_ready_1,
                    R.drawable.jingjing_ready_2,
                    R.drawable.jingjing_ready_1
                )
                var idx = 0
                while (true) {
                    frameRes = frames[idx % frames.size]
                    idx++
                    delay(220L)
                }
            }

            JingjingState.BLOCKED -> {
                isAsleep = false
                frameRes = R.drawable.jingjing_blocked
            }

            JingjingState.IDLE -> {
                if (pokeNonce > 0) {
                    if (isAsleep) {
                        frameRes = R.drawable.jingjing_idle_startle
                        delay(280L)
                    }
                    isAsleep = false
                    val waveFrames = intArrayOf(
                        R.drawable.jingjing_idle_wave_0,
                        R.drawable.jingjing_idle_wave_1,
                        R.drawable.jingjing_idle_wave_0,
                        R.drawable.jingjing_idle_wave_1
                    )
                    for (wf in waveFrames) {
                        frameRes = wf
                        delay(240L)
                    }
                }
                isAsleep = false
                frameRes = R.drawable.jingjing_idle_awake
                var elapsedMs = 0L
                val sleepThresholdMs = 45_000L
                while (true) {
                    if (elapsedMs >= sleepThresholdMs) {
                        frameRes = R.drawable.jingjing_idle_drowsy
                        delay(1800L)
                        isAsleep = true
                        frameRes = R.drawable.jingjing_idle_sleep
                        while (true) {
                            delay(5000L)
                        }
                    }
                    val waitMs = if ((elapsedMs / 1000L) % 2L == 0L) 3400L else 4600L
                    delay(waitMs)
                    elapsedMs += waitMs
                    frameRes = R.drawable.jingjing_idle_blink
                    delay(145L)
                    elapsedMs += 145L
                    frameRes = R.drawable.jingjing_idle_awake
                }
            }
        }
    }

    val infinite = rememberInfiniteTransition(label = "jingjingMotion")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (state) {
                    JingjingState.WORKING -> 640
                    JingjingState.READY -> 520
                    JingjingState.NEED_INPUT -> 1400
                    JingjingState.BLOCKED -> 2200
                    JingjingState.IDLE -> 2400
                },
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "petBreath"
    )

    val dy = when (state) {
        JingjingState.READY -> -5f * phase
        JingjingState.WORKING -> -1.6f * phase
        JingjingState.NEED_INPUT -> -2.4f * phase
        JingjingState.IDLE -> -1.4f * phase
        JingjingState.BLOCKED -> 0.8f * phase
    }
    val scaleY = when (state) {
        JingjingState.IDLE -> 1f + 0.018f * phase
        JingjingState.READY -> 1f + 0.03f * phase
        else -> 1f
    }
    val rot = when (state) {
        JingjingState.NEED_INPUT -> -2.2f + 4.4f * phase
        JingjingState.WORKING -> -1.0f + 2.0f * phase
        else -> 0f
    }

    Box(
        modifier = modifier
            .size(size)
            .then(
                if (interactive) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (state == JingjingState.IDLE) {
                            pokeNonce += 1
                        }
                        onTap?.invoke()
                    }
                } else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = frameRes),
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = dy
                    this.scaleY = scaleY
                    rotationZ = rot
                }
        )
    }
}
