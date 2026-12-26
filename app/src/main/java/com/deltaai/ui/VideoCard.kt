package com.deltaai.ui

import android.speech.tts.TextToSpeech
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin

private class Scene(val emoji: String, val title: String, val text: String, val narration: String, val color: Color)

private class Video(val title: String, val scenes: List<Scene>)

private fun parseVideo(json: String): Video? = runCatching {
    val o = JSONObject(json)
    val list = o.getJSONArray("scenes")
    val scenes = (0 until minOf(list.length(), 12)).map { i ->
        val s = list.getJSONObject(i)
        val color = runCatching { Color(android.graphics.Color.parseColor(s.optString("color"))) }
            .getOrDefault(Color(0xFF1B5E20))
        Scene(
            emoji = s.optString("emoji", "✨"),
            title = s.optString("title"),
            text = s.optString("text"),
            narration = s.optString("narration", s.optString("text")),
            color = color,
        )
    }
    if (scenes.isEmpty()) null else Video(o.optString("title", "Ролик"), scenes)
}.getOrNull()

/** Проигрывает сценарий ИИ как анимированный ролик с озвучкой. */
@Composable
fun VideoCard(json: String) {
    val scheme = MaterialTheme.colorScheme
    val video = remember(json) { parseVideo(json) }
    if (video == null) {
        Text("🎬 Готовлю ролик…", color = scheme.onSurfaceVariant)
        return
    }

    val context = LocalContext.current
    var index by remember(json) { mutableIntStateOf(0) }
    var playing by remember(json) { mutableStateOf(false) }
    var finished by remember(json) { mutableStateOf(false) }
    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    var ready by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose { tts?.shutdown() }
    }

    LaunchedEffect(playing, index) {
        if (!playing) {
            tts?.stop()
            return@LaunchedEffect
        }
        var waited = 0
        while (!ready && waited < 3000) {
            delay(100)
            waited += 100
        }
        val scene = video.scenes[index]
        tts?.language = Locale("ru", "RU")
        tts?.speak(scene.narration, TextToSpeech.QUEUE_FLUSH, null, "scene")
        delay(maxOf(3500L, scene.narration.length * 60L))
        while (tts?.isSpeaking == true) delay(200)
        if (index < video.scenes.lastIndex) {
            index++
        } else {
            playing = false
            finished = true
        }
    }

    val scene = video.scenes[index]
    val time = rememberInfiniteTransition(label = "video").animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(6000, easing = LinearEasing), RepeatMode.Restart),
        label = "videoTime",
    )
    val progress by animateFloatAsState(
        targetValue = if (finished) 1f else (index + if (playing) 1f else 0f) / video.scenes.size,
        animationSpec = tween(900),
        label = "videoProgress",
    )

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color.Black)
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(280.dp)
        ) {
            AnimatedContent(
                targetState = index,
                transitionSpec = {
                    (slideInHorizontally(tween(600)) { it } + fadeIn(tween(600))) togetherWith
                        (slideOutHorizontally(tween(600)) { -it } + fadeOut(tween(400)))
                },
                label = "scene",
            ) { i ->
                val s = video.scenes[i]
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Brush.verticalGradient(listOf(s.color, Color.Black))),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(Modifier.fillMaxSize()) {
                        repeat(7) { n ->
                            val t = time.value + n
                            drawCircle(
                                color = Color.White.copy(alpha = 0.07f),
                                radius = size.width * (0.04f + 0.02f * (n % 3)),
                                center = Offset(
                                    size.width * ((n * 0.17f + 0.08f * sin(t)) % 1f),
                                    size.height * (0.5f + 0.4f * sin(t * 1f + n * 2f)),
                                ),
                            )
                        }
                    }
                    Column(
                        Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AnimatedContent(
                            targetState = s.emoji,
                            transitionSpec = { scaleIn(tween(700)) togetherWith fadeOut() },
                            label = "emoji",
                        ) { Text(it, fontSize = 64.sp) }
                        Text(s.title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                        Text(
                            s.text,
                            color = Color(0xFFE0E0E0),
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth(),
            color = scheme.primary,
        )
        Row(Modifier.padding(start = 4.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = {
                    if (tts == null) {
                        tts = TextToSpeech(context.applicationContext) { ready = it == TextToSpeech.SUCCESS }
                    }
                    if (finished) {
                        finished = false
                        index = 0
                    }
                    playing = !playing
                },
            ) {
                Icon(
                    when {
                        playing -> Icons.Default.Pause
                        finished -> Icons.Default.Replay
                        else -> Icons.Default.PlayArrow
                    },
                    contentDescription = "Смотреть",
                    tint = scheme.primary,
                )
            }
            Text(video.title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text("${index + 1}/${video.scenes.size}", color = scheme.onSurfaceVariant, fontSize = 12.sp)
        }
    }
}
