package com.deltaai.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import kotlin.math.sin
import kotlin.random.Random

enum class Weather(val label: String) {
    NONE("✨ Искры"),
    SNOW("❄️ Снег"),
    RAIN("🌧️ Дождь"),
    LEAVES("🍂 Листопад"),
}

/** Выбранный эффект, общий для всех экранов. Загружается и сохраняется в MainActivity и панели. */
object WeatherState {
    var current = mutableStateOf(Weather.NONE)
}

/** Случайные параметры одной капли, снежинки или листа. */
private class Drop(val x: Float, val y: Float, val size: Float, val speed: Float, val phase: Float, val kind: Int)

private val leafColors = listOf(Color(0xFFFF8F00), Color(0xFFD84315), Color(0xFFFFC107), Color(0xFF8D6E63))

/** Фон по выбору пользователя: искры, снег, дождь или листья. */
@Composable
fun Atmosphere(modifier: Modifier = Modifier) {
    val weather = WeatherState.current.value
    if (weather == Weather.NONE) {
        Particles(modifier, count = 20)
        return
    }

    val drops = remember(weather) {
        val r = Random(11)
        val count = when (weather) {
            Weather.RAIN -> 110
            Weather.SNOW -> 90
            else -> 24
        }
        List(count) {
            Drop(r.nextFloat(), r.nextFloat(), r.nextFloat(), 0.6f + r.nextFloat() * 0.8f, r.nextFloat() * 6.28f, r.nextInt(4))
        }
    }
    val seconds = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (true) {
            withFrameNanos { seconds.floatValue = (it - start) / 1_000_000_000f }
        }
    }
    val leaf = remember {
        Path().apply {
            moveTo(0f, -1f)
            quadraticTo(0.9f, -0.4f, 0f, 1f)
            quadraticTo(-0.9f, -0.4f, 0f, -1f)
            close()
        }
    }

    Canvas(modifier) {
        val t = seconds.floatValue
        drops.forEach { d ->
            when (weather) {
                Weather.SNOW -> drawSnow(d, t)
                Weather.RAIN -> drawRain(d, t)
                else -> drawLeaf(d, t, leaf)
            }
        }
    }
}

/** Положение по вертикали 0..1 с небольшим запасом за краями экрана. */
private fun fall(d: Drop, t: Float, screensPerSecond: Float): Float =
    (d.y + t * screensPerSecond * d.speed) % 1f * 1.1f - 0.05f

private fun DrawScope.drawSnow(d: Drop, t: Float) {
    val x = d.x * size.width + sin(t * d.speed + d.phase) * 18f * density
    drawCircle(
        color = Color.White.copy(alpha = 0.35f + 0.4f * d.size),
        radius = (1.2f + 2.8f * d.size) * density,
        center = Offset(x, fall(d, t, 0.08f) * size.height),
    )
}

private fun DrawScope.drawRain(d: Drop, t: Float) {
    val y = fall(d, t, 0.9f) * size.height
    val length = (12f + 18f * d.size) * density
    val x = d.x * size.width * 1.2f - y * 0.18f
    drawLine(
        color = Color(0xFF9FD8FF).copy(alpha = 0.2f + 0.3f * d.size),
        start = Offset(x, y),
        end = Offset(x - length * 0.18f, y + length),
        strokeWidth = 1.3f * density,
        cap = StrokeCap.Round,
    )
}

private fun DrawScope.drawLeaf(d: Drop, t: Float, leaf: Path) {
    val x = d.x * size.width + sin(t * 0.9f * d.speed + d.phase) * 45f * density
    val y = fall(d, t, 0.07f) * size.height
    val scalePx = (7f + 7f * d.size) * density
    translate(x, y) {
        rotate(degrees = sin(t * d.speed + d.phase) * 70f + d.phase * 57f, pivot = Offset.Zero) {
            drawContext.transform.scale(scalePx, scalePx, Offset.Zero)
            drawPath(leaf, leafColors[d.kind].copy(alpha = 0.85f))
        }
    }
}
