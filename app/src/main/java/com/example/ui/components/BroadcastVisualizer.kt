package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun BroadcastEqualizerBars(
    isPlaying: Boolean,
    barColor: Color,
    modifier: Modifier = Modifier,
    barCount: Int = 4,
) {
    if (isPlaying) {
        val transition = rememberInfiniteTransition(label = "eq_bars")
        val phase by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "eq_phase",
        )
        EqualizerCanvas(
            isPlaying = true,
            phase = phase,
            barColor = barColor,
            barCount = barCount,
            modifier = modifier,
        )
    } else {
        EqualizerCanvas(
            isPlaying = false,
            phase = 0f,
            barColor = barColor,
            barCount = barCount,
            modifier = modifier,
        )
    }
}

@Composable
private fun EqualizerCanvas(
    isPlaying: Boolean,
    phase: Float,
    barColor: Color,
    barCount: Int,
    modifier: Modifier,
) {
    Canvas(modifier = modifier) {
        val gap = size.width * 0.14f
        val totalGaps = gap * (barCount - 1)
        val barWidth = ((size.width - totalGaps) / barCount).coerceAtLeast(2f)
        val corner = CornerRadius(barWidth / 2f, barWidth / 2f)

        for (i in 0 until barCount) {
            val factor = if (isPlaying) {
                0.28f + 0.72f * ((sin(phase + i * 1.15f) + 1f) * 0.5f)
            } else {
                when (i % 4) {
                    0 -> 0.35f
                    1 -> 0.65f
                    2 -> 0.45f
                    else -> 0.25f
                }
            }
            val barHeight = (size.height * factor).coerceAtLeast(barWidth)
            val left = i * (barWidth + gap)
            val top = size.height - barHeight
            drawRoundRect(
                color = barColor,
                topLeft = Offset(left, top),
                size = Size(barWidth, barHeight),
                cornerRadius = corner,
            )
        }
    }
}

@Composable
fun StudioTunerWaveform(
    isPlaying: Boolean,
    isBuffering: Boolean,
    accentColor: Color,
    trackColor: Color,
    modifier: Modifier = Modifier,
) {
    if (isPlaying || isBuffering) {
        val transition = rememberInfiniteTransition(label = "studio_wave")
        val phase by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "wave_phase",
        )
        WaveformCanvas(
            isPlaying = isPlaying,
            isBuffering = isBuffering,
            phase = phase,
            accentColor = accentColor,
            trackColor = trackColor,
            modifier = modifier,
        )
    } else {
        WaveformCanvas(
            isPlaying = false,
            isBuffering = false,
            phase = 0f,
            accentColor = accentColor,
            trackColor = trackColor,
            modifier = modifier,
        )
    }
}

@Composable
private fun WaveformCanvas(
    isPlaying: Boolean,
    isBuffering: Boolean,
    phase: Float,
    accentColor: Color,
    trackColor: Color,
    modifier: Modifier,
) {
    Canvas(modifier = modifier) {
        val tickCount = 28
        val step = size.width / tickCount
        val centerY = size.height / 2f

        for (i in 0 until tickCount) {
            val normalized = i.toFloat() / (tickCount - 1)
            val envelope = sin(normalized * PI).toFloat()
            val amplitude = when {
                isPlaying -> (0.25f + 0.75f * ((sin(phase * 1.6f + i * 0.55f) + 1f) * 0.5f)) * envelope
                isBuffering -> (0.2f + 0.35f * ((sin(phase + i * 0.4f) + 1f) * 0.5f)) * envelope
                else -> 0.16f * envelope + 0.08f
            }
            val barHeight = (size.height * amplitude).coerceAtLeast(6f)
            val x = i * step + step * 0.25f
            val width = (step * 0.45f).coerceAtLeast(3f)
            val isAccent = isPlaying && (i % 2 == 0)
            drawRoundRect(
                color = if (isAccent) accentColor else trackColor.copy(alpha = if (isPlaying) 0.7f else 0.45f),
                topLeft = Offset(x, centerY - barHeight / 2f),
                size = Size(width, barHeight),
                cornerRadius = CornerRadius(width / 2f, width / 2f),
            )
        }
    }
}
