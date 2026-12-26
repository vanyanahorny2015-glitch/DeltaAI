package com.deltaai.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb

val DefaultThemeColor = Color(0xFF39FF14)

/** Быстрые цвета. Любой другой выбирается ползунком оттенка в панели. */
val ThemePresets: List<Pair<String, Color>> = listOf(
    "Неон" to Color(0xFF39FF14),
    "Лёд" to Color(0xFF00E5FF),
    "Океан" to Color(0xFF4C8DFF),
    "Космос" to Color(0xFFB388FF),
    "Маджента" to Color(0xFFFF4DA6),
    "Алый" to Color(0xFFFF5252),
    "Закат" to Color(0xFFFF9100),
    "Солнце" to Color(0xFFFFEA00),
)

fun hueOf(color: Color): Float {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(color.toArgb(), hsv)
    return hsv[0]
}

fun colorFromHue(hue: Float): Color = Color.hsv(hue.coerceIn(0f, 360f), 0.75f, 1f)

@Composable
fun DeltaTheme(seed: Color, content: @Composable () -> Unit) {
    // Цвет плавно перетекает, поэтому смена темы выглядит мягко
    val primary by animateColorAsState(seed, tween(250), label = "primary")

    // Фон и поверхности слегка подкрашены цветом темы
    val background = lerp(Color(0xFF050505), primary, 0.04f)
    val surface = lerp(Color(0xFF0F0F0F), primary, 0.06f)
    val surfaceVariant = lerp(Color(0xFF191919), primary, 0.10f)

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = primary,
            onPrimary = Color.Black,
            secondary = lerp(primary, Color.Black, 0.3f),
            background = background,
            onBackground = Color(0xFFF2F2F2),
            surface = surface,
            onSurface = Color(0xFFF2F2F2),
            surfaceVariant = surfaceVariant,
            onSurfaceVariant = Color(0xFFB8B8B8),
            outline = primary.copy(alpha = 0.45f),
            outlineVariant = primary.copy(alpha = 0.18f),
        ),
        content = content,
    )
}
