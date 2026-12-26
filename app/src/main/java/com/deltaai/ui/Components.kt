package com.deltaai.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deltaai.R
import kotlinx.coroutines.delay
import java.time.LocalTime

/** Логотип с мягко пульсирующим свечением цвета темы. */
@Composable
fun GlowLogo(size: Dp, modifier: Modifier = Modifier, intensity: Float = 0.6f) {
    val primary = MaterialTheme.colorScheme.primary
    val transition = rememberInfiniteTransition(label = "glow")
    val pulse by transition.animateFloat(
        initialValue = 0.5f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1700, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse",
    )
    Box(
        modifier = modifier
            .size(size * 1.7f)
            .drawWithContent {
                drawContent()
                // Screen поверх чёрного фона картинки даёт чистое свечение
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(primary.copy(alpha = intensity * pulse), androidx.compose.ui.graphics.Color.Transparent)
                    ),
                    blendMode = BlendMode.Screen,
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.logo),
            contentDescription = "DeltaAI",
            modifier = Modifier.size(size),
        )
    }
}

/** Плавное появление снизу с задержкой, чтобы элементы выезжали по очереди. */
@Composable
fun StaggerIn(delayMs: Long, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(delayMs)
        visible = true
    }
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn(tween(450)) + slideInVertically(tween(450)) { it / 4 },
    ) {
        content()
    }
}

private class Suggestion(val emoji: String, val title: String, val hint: String, val prompt: String)

private val suggestions = listOf(
    Suggestion("💻", "Напиши код", "калькулятор на Kotlin", "Напиши на Kotlin простой калькулятор и объясни, как он работает"),
    Suggestion("🌐", "Найди в сети", "главные новости", "Найди в интернете главные новости за сегодня и кратко перескажи"),
    Suggestion("🧠", "Объясни", "как работает нейросеть", "Объясни простыми словами, как работает нейросеть"),
    Suggestion("✨", "Придумай", "идеи для проекта", "Придумай 5 идей для pet-проекта под Android"),
)

/** Приветствие по времени суток или одна из других фраз. */
private fun greeting(name: String): Pair<String, String> {
    val daytime = when (LocalTime.now().hour) {
        in 5..11 -> "Доброе утро"
        in 12..17 -> "Добрый день"
        in 18..22 -> "Добрый вечер"
        else -> "Доброй ночи"
    }
    val titles = listOf(
        "$daytime, $name!",
        "$daytime, $name!",
        "Привет, $name!",
        "Рад видеть, $name!",
        "С возвращением, $name!",
        "Как дела, $name?",
    )
    val subtitles = listOf(
        "Чем могу помочь?",
        "Что будем делать сегодня?",
        "О чём поговорим?",
        "Есть идея? Давайте обсудим",
        "Напишем немного кода?",
    )
    return titles.random() to subtitles.random()
}

/** Экран нового чата: приветствие и карточки с быстрыми запросами. */
@Composable
fun EmptyChat(userName: String, chatId: Long?, onPick: (String) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    // Новая фраза для каждого нового чата
    val (title, subtitle) = remember(chatId, userName) { greeting(userName) }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            StaggerIn(0) { GlowLogo(96.dp) }
            StaggerIn(150) { Text(title, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = scheme.onBackground, textAlign = TextAlign.Center) }
            StaggerIn(250) {
                Text(subtitle, color = scheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
            }
            Spacer(Modifier.height(28.dp))
            suggestions.chunked(2).forEachIndexed { row, pair ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    pair.forEachIndexed { col, s ->
                        StaggerIn(delayMs = 400L + (row * 2 + col) * 120L, modifier = Modifier.weight(1f)) {
                            SuggestionCard(s) { onPick(s.prompt) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SuggestionCard(s: Suggestion, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(18.dp)
    val source = remember { MutableInteractionSource() }
    Column(
        Modifier
            .fillMaxWidth()
            .pressScale(source)
            .clip(shape)
            .background(Brush.linearGradient(listOf(scheme.primary.copy(alpha = 0.18f), scheme.surfaceVariant)), shape)
            .border(1.dp, scheme.primary.copy(alpha = 0.35f), shape)
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(14.dp),
    ) {
        Text(s.emoji, fontSize = 24.sp)
        Spacer(Modifier.height(6.dp))
        Text(s.title, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
        Text(s.hint, fontSize = 12.sp, color = scheme.onSurfaceVariant)
    }
}
