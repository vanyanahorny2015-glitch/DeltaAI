package com.deltaai.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Base64
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.deltaai.data.Attachment
import com.deltaai.data.Role
import kotlinx.coroutines.delay
import java.io.ByteArrayOutputStream
import java.util.Locale

private enum class Phase { STARTING, LISTENING, THINKING, SPEAKING, IDLE }

private enum class Gender(val label: String, val pitch: Float, val codes: List<String>) {
    // codes: части имён голосов Google, по которым обычно можно угадать пол
    FEMALE("Женский", 1.1f, listOf("-x-ruc", "-x-rue", "-x-dfc", "-x-sfg", "-x-tpf", "#female")),
    MALE("Мужской", 0.75f, listOf("-x-rud", "-x-ruf", "-x-iom", "-x-iol", "-x-tpd", "#male")),
}

private fun voicesFor(tts: TextToSpeech, locale: Locale): List<Voice> = runCatching {
    tts.voices.orEmpty()
        .filter {
            it.locale.language == locale.language &&
                TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features
        }
        // сначала голоса, которые работают без интернета
        .sortedWith(compareBy<Voice> { it.isNetworkConnectionRequired }.thenBy { it.name })
}.getOrDefault(emptyList())

/** Выбранный вручную голос, иначе угаданный по имени, иначе обычный с изменённой высотой. */
private fun applyVoice(tts: TextToSpeech, locale: Locale, gender: Gender, prefs: SharedPreferences) {
    tts.language = locale
    val voices = voicesFor(tts, locale)
    val saved = prefs.getString("voice_${gender.name}_${locale.language}", null)
    val chosen = voices.firstOrNull { it.name == saved }
    val guessed = chosen ?: voices.firstOrNull { v -> gender.codes.any { v.name.lowercase().contains(it) } }
    if (guessed != null) tts.voice = guessed
    // высоту меняем, только если настоящий голос нужного пола не найден
    tts.setPitch(if (guessed != null) 1f else gender.pitch)
}

/** Убирает из ответа то, что не нужно читать вслух: код, ссылки, разметку, источники. */
private fun speakable(text: String): String = text
    .substringBefore("**Источники**")
    .replace(Regex("```deltavideo[\\s\\S]*?(```|$)"), " Ролик готов, он в чате. ")
    .replace(Regex("```[\\s\\S]*?(```|$)"), " Код смотрите в чате. ")
    .replace(Regex("\\[([^\\]]*)]\\([^)]*\\)"), "$1")
    .replace(Regex("https?://\\S+"), "")
    .replace(Regex("[*#`_>|]"), "")
    .trim()
    .take(3500)

/** Снимок того, что сейчас на экране камеры. */
private fun grabFrame(view: PreviewView): Attachment? {
    val bmp = view.bitmap ?: return null
    val k = minOf(1f, 1280f / maxOf(bmp.width, bmp.height))
    val small = Bitmap.createScaledBitmap(bmp, (bmp.width * k).toInt(), (bmp.height * k).toInt(), true)
    val out = ByteArrayOutputStream()
    small.compress(Bitmap.CompressFormat.JPEG, 80, out)
    return Attachment(
        name = "кадр с камеры",
        mime = "image/jpeg",
        dataB64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP),
        liveFrame = true,
    )
}

/** Живая картинка с камеры. Камера выключается, когда экран закрыт. */
@Composable
private fun CameraPreview(view: PreviewView, front: Boolean) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val controller = remember { LifecycleCameraController(context) }
    DisposableEffect(owner) {
        view.controller = controller
        controller.bindToLifecycle(owner)
        onDispose {
            controller.unbind()
            view.controller = null
        }
    }
    LaunchedEffect(front) {
        controller.cameraSelector =
            if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
    }
    AndroidView(factory = { view }, modifier = Modifier.fillMaxSize())
}

/** Голосовой разговор: слушает, отправляет, озвучивает ответ и снова слушает. */
@Composable
fun VoiceScreen(vm: ChatViewModel, onClose: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val scheme = MaterialTheme.colorScheme

    var phase by remember { mutableStateOf(Phase.STARTING) }
    var heard by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var level by remember { mutableFloatStateOf(0f) }
    var ttsReady by remember { mutableStateOf<Boolean?>(null) }
    var granted by remember {
        mutableStateOf(
            context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }

    val recognizer = remember {
        if (SpeechRecognizer.isRecognitionAvailable(context)) SpeechRecognizer.createSpeechRecognizer(context) else null
    }
    val tts = remember { TextToSpeech(context.applicationContext) { ttsReady = it == TextToSpeech.SUCCESS } }

    val prefs = remember { context.getSharedPreferences("deltaai", Context.MODE_PRIVATE) }
    var gender by remember {
        mutableStateOf(Gender.entries.firstOrNull { it.name == prefs.getString("gender", null) } ?: Gender.FEMALE)
    }
    var voiceInfo by remember { mutableStateOf("") }

    var cameraOn by remember { mutableStateOf(false) }
    var frontCamera by remember { mutableStateOf(false) }
    val previewView = remember {
        PreviewView(context).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE }
    }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        cameraOn = ok
        if (!ok) Toast.makeText(context, "Нет доступа к камере", Toast.LENGTH_SHORT).show()
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
        if (!ok) {
            phase = Phase.IDLE
            note = "Разрешите доступ к микрофону в настройках приложения"
        }
    }

    fun listen() {
        tts.stop()
        note = ""
        heard = ""
        if (recognizer == null) {
            phase = Phase.IDLE
            note = "На устройстве нет распознавания речи"
            return
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        phase = Phase.LISTENING
        recognizer.startListening(intent)
    }

    /** Останавливает разговор и проигрывает пример выбранного голоса. */
    fun preview() {
        if (ttsReady != true || phase == Phase.THINKING) return
        phase = Phase.IDLE
        note = ""
        recognizer?.cancel()
        tts.stop()
        applyVoice(tts, Locale("ru", "RU"), gender, prefs)
        tts.speak("Привет! Я Дельта эй ай. Вот так звучит мой голос.", TextToSpeech.QUEUE_FLUSH, null, "sample")
    }

    fun chooseGender(g: Gender) {
        gender = g
        voiceInfo = ""
        prefs.edit().putString("gender", g.name).apply()
        preview()
    }

    fun nextVoice() {
        val locale = Locale("ru", "RU")
        val voices = voicesFor(tts, locale)
        if (voices.size < 2) {
            voiceInfo = "На телефоне только один русский голос"
            preview()
            return
        }
        val key = "voice_${gender.name}_${locale.language}"
        applyVoice(tts, locale, gender, prefs)
        val index = (voices.indexOfFirst { it.name == tts.voice?.name } + 1) % voices.size
        prefs.edit().putString(key, voices[index].name).apply()
        voiceInfo = "Голос ${index + 1} из ${voices.size}"
        preview()
    }

    DisposableEffect(Unit) {
        view.keepScreenOn = true
        recognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle?) {
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                level = 0f
                if (text.isNullOrBlank()) {
                    phase = Phase.IDLE
                    note = "Не расслышал. Нажмите на круг"
                } else if (vm.busy) {
                    phase = Phase.IDLE
                    note = "Подождите, я ещё отвечаю на прошлый вопрос"
                } else {
                    heard = text
                    answer = ""
                    phase = Phase.THINKING
                    vm.send(text, if (cameraOn) grabFrame(previewView) else null)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()?.let { heard = it }
            }

            override fun onError(error: Int) {
                if (phase != Phase.LISTENING) return
                level = 0f
                phase = Phase.IDLE
                note = "Не расслышал. Нажмите на круг"
            }

            override fun onRmsChanged(rmsdB: Float) {
                level = (rmsdB / 10f).coerceIn(0f, 1f)
            }

            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}

            override fun onDone(utteranceId: String?) {
                // другой поток: только меняем состояние, микрофон включит LaunchedEffect
                if (phase == Phase.SPEAKING) phase = Phase.STARTING
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                phase = Phase.IDLE
            }
        })
        onDispose {
            view.keepScreenOn = false
            recognizer?.destroy()
            tts.stop()
            tts.shutdown()
        }
    }

    LaunchedEffect(Unit) {
        if (!granted) permission.launch(Manifest.permission.RECORD_AUDIO)
    }

    LaunchedEffect(phase, granted) {
        if (phase == Phase.STARTING && granted) {
            delay(350) // чтобы микрофон не поймал хвост собственной речи
            listen()
        }
    }

    LaunchedEffect(phase, vm.busy, ttsReady) {
        if (phase != Phase.THINKING || vm.busy) return@LaunchedEffect
        val reply = vm.current()?.messages?.lastOrNull()?.takeIf { it.role == Role.AI } ?: return@LaunchedEffect
        answer = reply.text
        when (ttsReady) {
            null -> {} // голос ещё загружается
            false -> {
                phase = Phase.IDLE
                note = "Озвучка на устройстве недоступна"
            }
            true -> {
                val say = speakable(reply.text)
                val locale = if (say.any { it in 'а'..'я' || it in 'А'..'Я' }) Locale("ru", "RU") else Locale.US
                applyVoice(tts, locale, gender, prefs)
                phase = Phase.SPEAKING
                if (tts.speak(say, TextToSpeech.QUEUE_FLUSH, null, "reply") != TextToSpeech.SUCCESS) {
                    phase = Phase.IDLE
                    note = "Не получилось озвучить ответ"
                }
            }
        }
    }

    BackHandler(onBack = onClose)

    val pulse = rememberInfiniteTransition(label = "orb").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "orbPulse",
    )
    val voice by animateFloatAsState(level, tween(100), label = "level")

    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) { detectTapGestures { } } // не пропускаем нажатия в чат под экраном
    ) {
        if (cameraOn) {
            CameraPreview(previewView, frontCamera)
            // затемнение снизу, чтобы текст читался поверх картинки
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.85f)))
            )
        } else {
            ShimmerBackground(Modifier.fillMaxSize())
            Atmosphere(Modifier.fillMaxSize())
        }
        val k = if (cameraOn) 0.55f else 1f
        Column(
            Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = {
                        when {
                            cameraOn -> cameraOn = false
                            context.checkSelfPermission(Manifest.permission.CAMERA) ==
                                PackageManager.PERMISSION_GRANTED -> cameraOn = true
                            else -> cameraPermission.launch(Manifest.permission.CAMERA)
                        }
                    },
                ) {
                    Icon(
                        if (cameraOn) Icons.Default.VideocamOff else Icons.Default.Videocam,
                        contentDescription = "Камера",
                        tint = scheme.primary,
                    )
                }
                if (cameraOn) {
                    IconButton(onClick = { frontCamera = !frontCamera }) {
                        Icon(Icons.Default.Cameraswitch, contentDescription = "Сменить камеру", tint = scheme.primary)
                    }
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onClose) {
                    Icon(Icons.Default.Close, contentDescription = "Закрыть", tint = scheme.onBackground)
                }
            }
            Spacer(Modifier.weight(1f))

            val source = remember { MutableInteractionSource() }
            Box(Modifier.size(240.dp * k), contentAlignment = Alignment.Center) {
                repeat(3) { i ->
                    Box(
                        Modifier
                            .size((150 + i * 30).dp * k)
                            .graphicsLayer {
                                val s = when (phase) {
                                    Phase.LISTENING -> 1f + voice * 0.12f * (i + 1)
                                    Phase.SPEAKING -> 1f + pulse.value * 0.07f * (i + 1)
                                    Phase.THINKING -> 0.9f + pulse.value * 0.1f
                                    else -> 1f
                                }
                                scaleX = s
                                scaleY = s
                            }
                            .background(scheme.primary.copy(alpha = 0.18f - i * 0.04f), CircleShape)
                    )
                }
                Box(
                    Modifier
                        .size(120.dp * k)
                        .pressScale(source)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(scheme.primary, scheme.secondary)))
                        .clickable(interactionSource = source, indication = null) {
                            when {
                                !granted -> permission.launch(Manifest.permission.RECORD_AUDIO)
                                phase == Phase.SPEAKING || phase == Phase.IDLE -> listen()
                                phase == Phase.LISTENING -> recognizer?.stopListening()
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (phase == Phase.SPEAKING) Icons.Default.Stop else Icons.Default.Mic,
                        contentDescription = "Микрофон",
                        tint = Color.Black,
                        modifier = Modifier.size(44.dp * k),
                    )
                }
            }

            Spacer(Modifier.height(24.dp))
            Text(
                when (phase) {
                    Phase.STARTING -> "Секунду…"
                    Phase.LISTENING -> "Слушаю…"
                    Phase.THINKING -> "Думаю…"
                    Phase.SPEAKING -> "Говорю. Нажмите, чтобы перебить"
                    Phase.IDLE -> note.ifEmpty { "Нажмите и говорите" }
                },
                fontSize = 18.sp,
                color = scheme.onBackground,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(20.dp))
            Text(heard, color = scheme.primary, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(10.dp))
            Text(
                speakable(answer),
                color = scheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = if (cameraOn) 3 else 5,
                overflow = TextOverflow.Ellipsis,
            )
            if (!cameraOn) {
                Spacer(Modifier.weight(1f))

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Gender.entries.forEach { g ->
                        FilterChip(
                            selected = g == gender,
                            onClick = { chooseGender(g) },
                            label = { Text(g.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = scheme.primary,
                                selectedLabelColor = Color.Black,
                            ),
                        )
                    }
                }
                TextButton(onClick = { nextVoice() }) {
                    Text("Другой голос", color = scheme.primary)
                }
                Text(voiceInfo, fontSize = 12.sp, color = scheme.onSurfaceVariant)
            }
        }
    }
}
