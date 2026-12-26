package com.deltaai.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.deltaai.R
import com.deltaai.data.AiModel
import com.deltaai.data.Attachment
import com.deltaai.data.ChatMessage
import com.deltaai.data.Role
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

@Composable
fun ChatScreen(vm: ChatViewModel, onMenu: () -> Unit) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme
    val session = vm.current()
    val messages = session?.messages.orEmpty()
    val listState = rememberLazyListState()
    var input by rememberSaveable { mutableStateOf("") }
    var voiceOpen by rememberSaveable { mutableStateOf(false) }
    var modelMenu by remember { mutableStateOf(false) }
    var plusMenu by remember { mutableStateOf(false) }
    var cameraUri by remember { mutableStateOf<Uri?>(null) }

    val filePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetMultipleContents()
    ) { uris -> if (uris.isNotEmpty()) vm.addFiles(uris) }

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetMultipleContents()
    ) { uris -> if (uris.isNotEmpty()) vm.addFiles(uris) }

    val camera = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { ok -> if (ok) cameraUri?.let { vm.addFiles(listOf(it)) } }

    fun takePhoto() {
        try {
            val dir = File(context.cacheDir, "camera").apply { mkdirs() }
            val file = File(dir, "photo_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
            cameraUri = uri
            camera.launch(uri)
        } catch (e: Exception) {
            Toast.makeText(context, "Камера недоступна", Toast.LENGTH_SHORT).show()
        }
    }

    val cameraPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { ok ->
        if (ok) takePhoto() else Toast.makeText(context, "Нет доступа к камере", Toast.LENGTH_SHORT).show()
    }

    val voice = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        val spoken = res.data
            ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()
        if (!spoken.isNullOrBlank()) {
            input = if (input.isBlank()) spoken else "$input $spoken"
        }
    }

    // Новое сообщение пользователя уезжает вверх, длинный ответ ИИ открывается с начала
    val count = messages.size
    LaunchedEffect(session?.id, count, vm.busy) {
        if (count > 0) listState.animateScrollToItem(if (vm.busy) count else count - 1)
    }

    Box(
        Modifier
            .fillMaxSize()
    ) {
        ShimmerBackground(Modifier.fillMaxSize())
        Atmosphere(Modifier.fillMaxSize())
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            // ---- верхняя панель ----
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onMenu) {
                    Icon(Icons.Default.Menu, contentDescription = "Меню", tint = scheme.primary)
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        text = session?.title ?: "DeltaAI",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 17.sp,
                        color = scheme.onBackground,
                    )
                    Box {
                        Row(
                            Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { modelMenu = true },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(scheme.primary)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(vm.model.label, fontSize = 12.sp, color = scheme.onSurfaceVariant)
                            Icon(
                                Icons.Default.ArrowDropDown,
                                contentDescription = "Выбрать модель",
                                tint = scheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        DropdownMenu(
                            expanded = modelMenu,
                            onDismissRequest = { modelMenu = false },
                            modifier = Modifier.widthIn(min = 270.dp),
                        ) {
                            AiModel.entries.forEach { m ->
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(
                                                m.label,
                                                fontWeight = if (m == vm.model) FontWeight.Bold else FontWeight.Normal,
                                                color = if (m == vm.model) scheme.primary else scheme.onSurface,
                                            )
                                            Text(m.hint, fontSize = 12.sp, color = scheme.onSurfaceVariant)
                                        }
                                    },
                                    trailingIcon = {
                                        if (m == vm.model) {
                                            Icon(Icons.Default.Check, contentDescription = "Выбрано", tint = scheme.primary)
                                        }
                                    },
                                    onClick = {
                                        vm.selectModel(m)
                                        modelMenu = false
                                    },
                                )
                            }
                        }
                    }
                }
                IconButton(onClick = { voiceOpen = true }) {
                    Icon(Icons.Default.GraphicEq, contentDescription = "Голосовой разговор", tint = scheme.primary)
                }
                IconButton(onClick = { vm.newChat() }) {
                    Icon(Icons.Default.Edit, contentDescription = "Новый чат", tint = scheme.primary)
                }
            }

            // ---- сообщения ----
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                if (messages.isEmpty()) {
                    EmptyChat(vm.userName, vm.currentId, onPick = { vm.send(it) })
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        itemsIndexed(messages, key = { _, m -> m.id }) { index, msg ->
                            MessageBubble(
                                msg = msg,
                                isLast = index == messages.lastIndex,
                                onRetry = { vm.retry() },
                                modifier = Modifier.animateItem(),
                            )
                        }
                        if (vm.busy) {
                            item(key = "typing") { TypingBubble(Modifier.animateItem()) }
                        }
                    }
                }
            }

            // ---- прикреплённые файлы ----
            if (vm.pending.isNotEmpty()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    vm.pending.toList().forEach { a ->
                        key(a) {
                            val state = remember { MutableTransitionState(false).apply { targetState = true } }
                            AnimatedVisibility(
                                visibleState = state,
                                enter = fadeIn() + scaleIn(initialScale = 0.8f),
                            ) {
                                FileChip(a, onRemove = { vm.removePending(a) })
                            }
                        }
                    }
                }
            }

            // ---- строка ввода ----
            val hasContent = input.isNotBlank() || vm.pending.isNotEmpty()
            val canSend = hasContent && !vm.busy
            val barShape = RoundedCornerShape(28.dp)
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                    .clip(barShape)
                    .background(scheme.surfaceVariant)
                    .border(1.dp, scheme.primary.copy(alpha = 0.30f), barShape)
                    .padding(horizontal = 2.dp, vertical = 2.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                Box {
                    IconButton(onClick = { plusMenu = true }) {
                        Icon(Icons.Default.Add, contentDescription = "Прикрепить", tint = scheme.primary)
                    }
                    DropdownMenu(expanded = plusMenu, onDismissRequest = { plusMenu = false }) {
                        DropdownMenuItem(
                            text = { Text("Фото из галереи") },
                            leadingIcon = { Icon(Icons.Default.PhotoLibrary, contentDescription = null, tint = scheme.primary) },
                            onClick = {
                                plusMenu = false
                                imagePicker.launch("image/*")
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Сделать фото") },
                            leadingIcon = { Icon(Icons.Default.PhotoCamera, contentDescription = null, tint = scheme.primary) },
                            onClick = {
                                plusMenu = false
                                if (context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                                    takePhoto()
                                } else {
                                    cameraPermission.launch(Manifest.permission.CAMERA)
                                }
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Файл") },
                            leadingIcon = { Icon(Icons.Default.Description, contentDescription = null, tint = scheme.primary) },
                            onClick = {
                                plusMenu = false
                                filePicker.launch("*/*")
                            },
                        )
                    }
                }
                BasicTextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp, vertical = 12.dp),
                    textStyle = TextStyle(color = scheme.onSurface, fontSize = 16.sp),
                    cursorBrush = SolidColor(scheme.primary),
                    maxLines = 6,
                    decorationBox = { inner ->
                        Box {
                            if (input.isEmpty()) {
                                Text("Сообщение DeltaAI", color = scheme.onSurfaceVariant, fontSize = 16.sp)
                            }
                            inner()
                        }
                    },
                )
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    AnimatedContent(
                        targetState = hasContent,
                        transitionSpec = {
                            (scaleIn() + fadeIn()) togetherWith (scaleOut() + fadeOut())
                        },
                        label = "action",
                    ) { has ->
                        if (has) {
                            val source = remember { MutableInteractionSource() }
                            Box(
                                Modifier
                                    .size(40.dp)
                                    .pressScale(source)
                                    .clip(CircleShape)
                                    .background(if (canSend) scheme.primary else scheme.primary.copy(alpha = 0.3f))
                                    .clickable(interactionSource = source, indication = null, enabled = canSend) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        vm.send(input)
                                        input = ""
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Default.ArrowUpward, contentDescription = "Отправить", tint = Color.Black)
                            }
                        } else {
                            IconButton(onClick = { startVoice(voice, context) }) {
                                Icon(Icons.Default.Mic, contentDescription = "Голосом", tint = scheme.primary)
                            }
                        }
                    }
                }
            }
        }
        AnimatedVisibility(
            visible = voiceOpen,
            enter = fadeIn(tween(300)) + scaleIn(tween(300), initialScale = 0.9f),
            exit = fadeOut(tween(250)) + scaleOut(tween(250), targetScale = 0.9f),
        ) {
            VoiceScreen(vm, onClose = { voiceOpen = false })
        }
    }
}

@Composable
private fun Avatar() {
    val scheme = MaterialTheme.colorScheme
    Image(
        painter = painterResource(R.drawable.logo),
        contentDescription = null,
        modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .border(1.dp, scheme.primary.copy(alpha = 0.6f), CircleShape),
    )
}

@Composable
private fun TypingBubble(modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 4.dp, bottomEnd = 18.dp)
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Avatar()
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier
                .clip(shape)
                .background(scheme.surfaceVariant)
                .border(1.dp, scheme.outlineVariant, shape)
                .padding(horizontal = 18.dp, vertical = 16.dp)
        ) {
            TypingDots()
        }
    }
}

@Composable
private fun TypingDots() {
    val scheme = MaterialTheme.colorScheme
    val transition = rememberInfiniteTransition(label = "typing")
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(3) { i ->
            val a by transition.animateFloat(
                initialValue = 0.25f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(500),
                    repeatMode = RepeatMode.Reverse,
                    initialStartOffset = StartOffset(i * 160),
                ),
                label = "dot$i",
            )
            Box(
                Modifier
                    .size(8.dp)
                    .graphicsLayer {
                        scaleX = 0.7f + 0.3f * a
                        scaleY = 0.7f + 0.3f * a
                        alpha = a
                    }
                    .background(scheme.primary, CircleShape)
            )
        }
    }
}

@Composable
private fun FileChip(a: Attachment, onRemove: (() -> Unit)?) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)
    val emoji = when {
        a.isImage -> "🖼️"
        a.isPdf -> "📕"
        a.text != null -> "📄"
        else -> "📎"
    }
    Row(
        Modifier
            .clip(shape)
            .background(scheme.primary.copy(alpha = 0.14f))
            .border(1.dp, scheme.primary.copy(alpha = 0.35f), shape)
            .padding(start = 10.dp, end = if (onRemove == null) 10.dp else 2.dp)
            .heightIn(min = 32.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "$emoji ${a.name}",
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            fontSize = 13.sp,
            color = scheme.onSurface,
            modifier = Modifier.widthIn(max = 180.dp),
        )
        if (onRemove != null) {
            IconButton(onClick = onRemove, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Default.Close, contentDescription = "Убрать", modifier = Modifier.size(14.dp), tint = scheme.onSurface)
            }
        }
    }
}

@Composable
fun MessageBubble(
    msg: ChatMessage,
    isLast: Boolean,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val isUser = msg.role == Role.USER
    val errorColor = Color(0xFFFF6B6B)

    // Появление: всплывает снизу, ответ ИИ ещё и «печатается»
    val enter = remember { Animatable(if (msg.animate) 0f else 1f) }
    var shown by remember {
        mutableIntStateOf(if (msg.animate && !isUser && !msg.isError) 0 else msg.text.length)
    }
    LaunchedEffect(msg.id) {
        if (msg.animate) {
            launch { enter.animateTo(1f, tween(380, easing = FastOutSlowInEasing)) }
            if (shown < msg.text.length) {
                val step = maxOf(2, msg.text.length / 110)
                while (shown < msg.text.length) {
                    shown = minOf(msg.text.length, shown + step)
                    delay(16)
                }
            } else {
                delay(400)
            }
            msg.animate = false
        }
    }
    val done = shown >= msg.text.length
    val visibleText = if (done) msg.text else msg.text.take(shown)

    val shape = RoundedCornerShape(
        topStart = 18.dp,
        topEnd = 18.dp,
        bottomStart = if (isUser) 18.dp else 4.dp,
        bottomEnd = if (isUser) 4.dp else 18.dp,
    )
    val bubbleBg = when {
        msg.isError -> Brush.linearGradient(listOf(errorColor.copy(alpha = 0.16f), errorColor.copy(alpha = 0.08f)))
        isUser -> Brush.linearGradient(listOf(scheme.primary.copy(alpha = 0.28f), scheme.primary.copy(alpha = 0.12f)))
        else -> Brush.linearGradient(listOf(scheme.surfaceVariant, scheme.surfaceVariant))
    }
    val borderColor = when {
        msg.isError -> errorColor.copy(alpha = 0.6f)
        isUser -> scheme.primary.copy(alpha = 0.6f)
        else -> scheme.outlineVariant
    }

    Row(
        modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = enter.value
                translationY = (1f - enter.value) * 36f
                translationX = (1f - enter.value) * if (isUser) 120f else -120f
                scaleX = 0.92f + 0.08f * enter.value
                scaleY = 0.92f + 0.08f * enter.value
            },
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Top,
    ) {
        if (!isUser) {
            Avatar()
            Spacer(Modifier.width(8.dp))
        }
        Column(
            modifier = Modifier.weight(1f, fill = false),
            horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
        ) {
            Column(
                Modifier
                    .widthIn(max = if (isUser) 320.dp else 640.dp)
                    .clip(shape)
                    .background(bubbleBg, shape)
                    .border(1.dp, borderColor, shape)
                    .padding(12.dp)
            ) {
                if (msg.isError) {
                    Text(msg.text, color = errorColor, fontSize = 15.sp)
                } else if (isUser) {
                    if (msg.text.isNotEmpty()) Text(msg.text, color = scheme.onSurface, fontSize = 15.sp, lineHeight = 22.sp)
                } else {
                    RichText(visibleText)
                }
                if (msg.attachments.isNotEmpty()) {
                    Column(
                        Modifier.padding(top = if (msg.text.isNotEmpty()) 8.dp else 0.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        msg.attachments.forEach { FileChip(it, onRemove = null) }
                    }
                }
            }

            if (!isUser && !msg.isError && done) {
                IconButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(msg.text))
                        Toast.makeText(context, "Скопировано", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        Icons.Default.ContentCopy,
                        contentDescription = "Копировать ответ",
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            if (msg.isError && isLast) {
                TextButton(onClick = onRetry) {
                    Icon(Icons.Default.Refresh, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Повторить", color = scheme.primary)
                }
            }
        }
    }
}

private fun startVoice(launcher: ActivityResultLauncher<Intent>, context: Context) {
    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
        putExtra(RecognizerIntent.EXTRA_PROMPT, "Говорите")
    }
    try {
        launcher.launch(intent)
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, "На устройстве нет распознавания речи", Toast.LENGTH_SHORT).show()
    }
}
