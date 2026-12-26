package com.deltaai.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class Role { USER, AI }

/** Режимы: id для API и название в приложении. */
enum class AiModel(val id: String, val label: String, val hint: String) {
    FAST("deepseek-flash", "DeltaAI Быстрый", "На каждый день, видит фото"),
    SMART("deepseek-v4-pro", "DeltaAI Умный", "Для сложного кода и задач"),
}

/**
 * Вложение. Текстовые файлы передаются текстом, картинки и PDF в base64.
 * dataB64 живёт только в памяти и после перезапуска приложения не восстанавливается.
 */
class Attachment(
    val name: String,
    val text: String? = null,
    val mime: String? = null,
    val dataB64: String? = null,
    val note: String? = null,
    /** Кадр камеры: отправляется в ИИ только с последним вопросом. */
    val liveFrame: Boolean = false,
) {
    val isImage: Boolean get() = mime?.startsWith("image/") == true
    val isPdf: Boolean get() = mime == "application/pdf"
}

class ChatMessage(
    val role: Role,
    val text: String,
    val attachments: List<Attachment> = emptyList(),
    val isError: Boolean = false,
    /** Одноразовый флаг: проиграть анимацию появления (и «печать» для ответа ИИ). */
    var animate: Boolean = false,
    val id: Long = System.nanoTime(),
)

class ChatSession(
    initialTitle: String = "Новый чат",
    val id: Long = System.nanoTime(),
    var updatedAt: Long = System.currentTimeMillis(),
) {
    var title by mutableStateOf(initialTitle)
    val messages = mutableStateListOf<ChatMessage>()
}
