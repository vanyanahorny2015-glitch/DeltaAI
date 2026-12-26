package com.deltaai.ui

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deltaai.R
import com.deltaai.data.ChatSession
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

private fun groupLabel(ms: Long): String {
    val day = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()
    val days = ChronoUnit.DAYS.between(day, LocalDate.now())
    return when {
        days <= 0L -> "Сегодня"
        days == 1L -> "Вчера"
        days < 7L -> "Последние 7 дней"
        else -> "Ранее"
    }
}

@Composable
fun DrawerContent(
    vm: ChatViewModel,
    themeColor: Color,
    onTheme: (Color) -> Unit,
    onPicked: () -> Unit,
    onLogout: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var toDelete by remember { mutableStateOf<ChatSession?>(null) }
    var query by remember { mutableStateOf("") }
    var themeOpen by remember { mutableStateOf(false) }
    var keyDialog by remember { mutableStateOf(false) }
    var keyInput by remember { mutableStateOf("") }

    ModalDrawerSheet(
        drawerContainerColor = scheme.surface,
        drawerContentColor = scheme.onSurface,
    ) {
        Column(
            Modifier
                .fillMaxHeight()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            // ---- шапка ----
            Row(
                Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    painter = painterResource(R.drawable.logo),
                    contentDescription = null,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .border(1.5.dp, scheme.primary, CircleShape),
                )
                Spacer(Modifier.width(10.dp))
                Text("DeltaAI", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = scheme.onSurface)
            }

            // ---- поиск ----
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(scheme.surfaceVariant)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.Search, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = TextStyle(color = scheme.onSurface, fontSize = 15.sp),
                    cursorBrush = SolidColor(scheme.primary),
                    modifier = Modifier.weight(1f),
                    decorationBox = { inner ->
                        Box {
                            if (query.isEmpty()) {
                                Text("Поиск по чатам", color = scheme.onSurfaceVariant, fontSize = 15.sp)
                            }
                            inner()
                        }
                    },
                )
                if (query.isNotEmpty()) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "Очистить",
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(18.dp)
                            .clickable { query = "" },
                    )
                }
            }
            Spacer(Modifier.height(8.dp))

            // ---- новый чат ----
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        vm.newChat()
                        onPicked()
                    }
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(scheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = Color.Black, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(12.dp))
                Text("Новый чат", fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
            }

            // ---- чаты по группам ----
            val filtered = vm.sessions
                .filter { query.isBlank() || it.title.contains(query.trim(), ignoreCase = true) }
                .sortedByDescending { it.updatedAt }
            val grouped = filtered.groupBy { groupLabel(it.updatedAt) }

            LazyColumn(modifier = Modifier.weight(1f)) {
                if (filtered.isEmpty()) {
                    item(key = "empty") {
                        Text(
                            "Ничего не найдено",
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }
                grouped.forEach { (label, list) ->
                    item(key = "h_$label") {
                        Text(
                            text = label,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 8.dp, top = 14.dp, bottom = 4.dp),
                        )
                    }
                    items(list, key = { it.id }) { s ->
                        val selected = s.id == vm.currentId
                        val rowBg by animateColorAsState(
                            targetValue = if (selected) scheme.primary.copy(alpha = 0.16f) else Color.Transparent,
                            animationSpec = tween(250),
                            label = "rowBg",
                        )
                        Text(
                            text = s.title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = if (selected) scheme.primary else scheme.onSurface,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            modifier = Modifier
                                .animateItem()
                                .fillMaxWidth()
                                .padding(vertical = 1.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(rowBg)
                                .pointerInput(s.id) {
                                    detectTapGestures(
                                        onLongPress = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            toDelete = s
                                        },
                                        onTap = {
                                            vm.select(s.id)
                                            onPicked()
                                        },
                                    )
                                }
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                        )
                    }
                }
            }
            Text(
                "Удерживайте чат, чтобы удалить",
                fontSize = 11.sp,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            )

            HorizontalDivider(color = scheme.outlineVariant)
            TextButton(onClick = { keyInput = ""; keyDialog = true }) {
                Text("🔑 Ключ ИИ", color = scheme.primary)
            }

            // ---- тема (раскрывается из профиля) ----
            AnimatedVisibility(
                visible = themeOpen,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column(Modifier.padding(top = 12.dp)) {
                    Text("ЦВЕТ ТЕМЫ", fontSize = 11.sp, letterSpacing = 1.5.sp, color = scheme.onSurfaceVariant)
                    Spacer(Modifier.height(10.dp))
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ThemePresets.forEach { (_, color) ->
                            PresetDot(color, selected = color.toArgb() == themeColor.toArgb()) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onTheme(color)
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    HueSlider(themeColor, onTheme)

                    Spacer(Modifier.height(8.dp))
                    Text("ЭФФЕКТ НА ФОНЕ", fontSize = 11.sp, letterSpacing = 1.5.sp, color = scheme.onSurfaceVariant)
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Weather.entries.forEach { w ->
                            FilterChip(
                                selected = w == WeatherState.current.value,
                                onClick = {
                                    WeatherState.current.value = w
                                    context.getSharedPreferences("deltaai", Context.MODE_PRIVATE)
                                        .edit().putString("weather", w.name).apply()
                                },
                                label = { Text(w.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = scheme.primary,
                                    selectedLabelColor = Color.Black,
                                ),
                            )
                        }
                    }
                }
            }

            // ---- профиль ----
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(scheme.primary, scheme.secondary))),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(vm.userName.take(1).uppercase(), color = Color.Black, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(vm.userName, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
                    Text("Аккаунт на этом телефоне", fontSize = 12.sp, color = scheme.onSurfaceVariant)
                }
                IconButton(onClick = onLogout) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Выйти", tint = scheme.onSurfaceVariant)
                }
                IconButton(onClick = { themeOpen = !themeOpen }) {
                    Icon(
                        Icons.Default.Palette,
                        contentDescription = "Тема",
                        tint = if (themeOpen) scheme.primary else scheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    if (keyDialog) {
        val prefs = context.getSharedPreferences("deltaai", Context.MODE_PRIVATE)
        AlertDialog(
            onDismissRequest = { keyDialog = false },
            title = { Text("Ключ ИИ") },
            text = {
                Column {
                    Text(
                        if (prefs.contains("api_key")) "Ключ сохранён. Можно вставить новый или удалить."
                        else "Вставьте ключ Anthropic API. Он хранится только на этом телефоне."
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = keyInput,
                        onValueChange = { keyInput = it },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        label = { Text("sk-ant-...") },
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = keyInput.isNotBlank(),
                    onClick = {
                        prefs.edit().putString("api_key", keyInput.trim()).apply()
                        keyDialog = false
                    },
                ) { Text("Сохранить") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        prefs.edit().remove("api_key").apply()
                        keyDialog = false
                    },
                ) { Text("Удалить ключ") }
            },
        )
    }

    toDelete?.let { s ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Удалить чат?") },
            text = { Text("«${s.title}» будет удалён без возможности восстановления.") },
            confirmButton = {
                TextButton(onClick = {
                    vm.delete(s.id)
                    toDelete = null
                }) { Text("Удалить", color = Color(0xFFFF6B6B)) }
            },
            dismissButton = {
                TextButton(onClick = { toDelete = null }) { Text("Отмена", color = scheme.primary) }
            },
        )
    }
}

@Composable
private fun PresetDot(color: Color, selected: Boolean, onClick: () -> Unit) {
    val ring by animateColorAsState(
        targetValue = if (selected) Color.White else Color.Transparent,
        animationSpec = tween(250),
        label = "ring",
    )
    val grow by animateFloatAsState(
        targetValue = if (selected) 1.15f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "grow",
    )
    Box(
        Modifier
            .size(36.dp)
            .scale(grow)
            .clip(CircleShape)
            .background(color)
            .border(3.dp, ring, CircleShape)
            .clickable(onClick = onClick),
    )
}

/** Ползунок оттенка: подойдёт любой цвет радуги. */
@Composable
private fun HueSlider(color: Color, onChange: (Color) -> Unit) {
    val hue = remember(color) { hueOf(color) }
    Box(
        Modifier
            .fillMaxWidth()
            .height(40.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp)
                .height(10.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(Brush.horizontalGradient(List(7) { Color.hsv(it * 60f, 0.75f, 1f) }))
        )
        Slider(
            value = hue,
            onValueChange = { onChange(colorFromHue(it)) },
            valueRange = 0f..360f,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = Color.Transparent,
                inactiveTrackColor = Color.Transparent,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
