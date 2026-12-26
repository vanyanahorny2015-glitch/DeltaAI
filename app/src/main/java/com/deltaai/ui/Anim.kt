package com.deltaai.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private class Particle(val x: Float, val y: Float, val radius: Float, val speed: Int, val phase: Float)

/** Светящиеся частицы цвета темы, медленно плывущие вверх. */
@Composable
fun Particles(modifier: Modifier = Modifier, count: Int = 28) {
    val color = MaterialTheme.colorScheme.primary
    val particles = remember(count) {
        val r = Random(7)
        List(count) {
            Particle(r.nextFloat(), r.nextFloat(), 1.5f + r.nextFloat() * 3.5f, 1 + r.nextInt(3), r.nextFloat())
        }
    }
    val time = rememberInfiniteTransition(label = "particles").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(24_000, easing = LinearEasing), RepeatMode.Restart),
        label = "time",
    )
    Canvas(modifier) {
        particles.forEach { p ->
            // целая скорость, чтобы на стыке цикла не было скачка
            val y = ((p.y - time.value * p.speed) % 1f + 1f) % 1f
            val wave = sin((time.value * p.speed + p.phase) * 2f * PI.toFloat())
            drawCircle(
                color = color.copy(alpha = 0.18f + 0.14f * wave),
                radius = p.radius * density,
                center = Offset((p.x + 0.03f * wave) * size.width, y * size.height),
            )
        }
    }
}

/** Элемент пружинисто сжимается, пока на него нажимают. */
@Composable
fun Modifier.pressScale(source: MutableInteractionSource): Modifier {
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "press",
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Переливающийся фон: большие цветные пятна плавают и меняют оттенок
 * вокруг цвета темы.
 */
@Composable
fun ShimmerBackground(modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val base = hueOf(scheme.primary)
    val transition = rememberInfiniteTransition(label = "shimmer")
    val time = transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(16_000, easing = LinearEasing), RepeatMode.Restart),
        label = "shimmerTime",
    )
    Canvas(modifier) {
        val t = time.value
        drawRect(scheme.background)
        repeat(3) { i ->
            val shift = i * 2.1f
            // оттенок гуляет примерно на ±60 градусов от цвета темы
            val hue = (base + (i - 1) * 40f + 25f * sin(t + shift) + 360f) % 360f
            val color = Color.hsv(hue, 0.8f, 1f)
            val center = Offset(
                size.width * (0.5f + 0.45f * sin(t + shift)),
                size.height * (0.2f + 0.3f * i + 0.12f * cos(t * 2f + shift)),
            )
            val radius = size.width * (0.85f + 0.2f * sin(t * 2f + shift))
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(color.copy(alpha = 0.24f), Color.Transparent),
                    center = center,
                    radius = radius,
                ),
                radius = radius,
                center = center,
            )
        }
    }
}
