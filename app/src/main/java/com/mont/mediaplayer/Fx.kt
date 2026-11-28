package com.mont.mediaplayer

import android.graphics.Bitmap
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.sin

/** Slowly breathing gradient background with drifting colored glows. */
@Composable
fun AnimatedBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val t = rememberInfiniteTransition(label = "bg")
    val p by t.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(14000, easing = LinearEasing), RepeatMode.Reverse),
        label = "p"
    )
    Box(
        modifier.fillMaxSize().drawBehind {
            val top = lerp(Color(0xFF0F0C29), Color(0xFF1B0B3A), p)
            val bottom = lerp(Color(0xFF24243E), Color(0xFF0B2545), p)
            drawRect(Brush.verticalGradient(listOf(top, Color(0xFF302B63), bottom)))
            val w = size.width
            val h = size.height
            val c1 = Offset(w * (0.2f + 0.6f * p), h * 0.25f)
            val c2 = Offset(w * (0.9f - 0.6f * p), h * 0.8f)
            drawCircle(Brush.radialGradient(listOf(Color(0x55B388FF), Color.Transparent), center = c1, radius = w * 0.7f), radius = w * 0.7f, center = c1)
            drawCircle(Brush.radialGradient(listOf(Color(0x44FF4081), Color.Transparent), center = c2, radius = w * 0.8f), radius = w * 0.8f, center = c2)
        },
        content = content
    )
}

/** Animated equalizer-style bars (decorative, reacts to play/pause). */
@Composable
fun Visualizer(playing: Boolean, color: Color, modifier: Modifier = Modifier, bars: Int = 28) {
    val level by animateFloatAsState(if (playing) 1f else 0.08f, tween(500), label = "lvl")
    var time by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(playing) {
        if (playing) {
            while (true) {
                androidx.compose.runtime.withFrameNanos { time = it / 1_000_000_000f }
            }
        }
    }
    Canvas(modifier) {
        val gap = 4.dp.toPx()
        val bw = (size.width - gap * (bars - 1)) / bars
        for (i in 0 until bars) {
            val phase = i * 0.55f
            val v = 0.25f + 0.75f * abs(sin(time * (1.6f + (i % 5) * 0.45f) + phase) * sin(time * 0.9f + i))
            val h = (size.height * v * level).coerceAtLeast(4.dp.toPx())
            drawRoundRect(
                color.copy(alpha = 0.55f + 0.45f * v),
                topLeft = Offset(i * (bw + gap), size.height - h),
                size = Size(bw, h),
                cornerRadius = CornerRadius(bw / 2)
            )
        }
    }
}

fun dominant(bmp: Bitmap?): Color {
    if (bmp == null) return Color(0xFF302B63)
    return try {
        Color(Bitmap.createScaledBitmap(bmp, 1, 1, true).getPixel(0, 0))
    } catch (_: Exception) {
        Color(0xFF302B63)
    }
}
