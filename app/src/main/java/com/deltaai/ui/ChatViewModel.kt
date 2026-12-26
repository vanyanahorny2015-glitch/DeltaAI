package com.deltaai.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.deltaai.BuildConfig
import com.deltaai.ai.AiClient
import com.deltaai.ai.AnthropicClient
import com.deltaai.data.AiModel
import com.deltaai.data.Attachment
import com.deltaai.data.ChatMessage
import com.deltaai.data.ChatSession
import com.deltaai.data.ChatStore
import com.deltaai.data.Role
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.Executors

private val TEXT_EXTENSIONS = setOf(
    "txt", "md", "kt", "java", "py", "js", "ts", "json", "xml", "csv",
    "html", "css", "gradle", "kts", "log", "yml", "yaml", "sh", "c", "cpp", "h", "sql", "toml", "ini"
)
private const val MAX_FILE_CHARS = 100_000
private const val MAX_PDF_BYTES = 8 * 1024 * 1024
private const val MAX_IMAGE_SIDE = 2000

class ChatViewModel(app: Application, val userName: String) : AndroidViewModel(app) {

    private val prefs = app.getSharedPreferences("deltaai", Context.MODE_PRIVATE)
    private val ai: AiClient = AnthropicClient { prefs.getString("api_key", null) ?: BuildConfig.ANTHROPIC_API_KEY }
    private val writer = Executors.newSingleThreadExecutor()

    val sessions = mutableStateListOf<ChatSession>()
    var currentId by mutableStateOf<Long?>(null)
    var busy by mutableStateOf(false)
    var model by mutableStateOf(
        AiModel.entries.firstOrNull { it.name == prefs.getString("model", null) } ?: AiModel.HAIKU
    )
    val pending = mutableStateListOf<Attachment>()

    init {
        sessions.addAll(ChatStore.load(app, userName))
        if (sessions.isEmpty()) newChat() else currentId = sessions.first().id
    }

    fun current(): ChatSession? = sessions.firstOrNull { it.id == currentId }

    fun newChat() {
        // Пустые чаты не плодим: открываем уже существующий
        val empty = sessions.firstOrNull { it.messages.isEmpty() }
        if (empty != null) {
            currentId = empty.id
            return
        }
        val s = ChatSession()
        sessions.add(0, s)
        currentId = s.id
    }

    fun selectModel(m: AiModel) {
        model = m
        prefs.edit().putString("model", m.name).apply()
    }

    fun select(id: Long) {
        currentId = id
    }

    fun delete(id: Long) {
        sessions.removeAll { it.id == id }
        if (currentId == id) {
            if (sessions.isEmpty()) newChat() else currentId = sessions.first().id
        }
        persist()
    }

    fun addFiles(uris: List<Uri>) {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                uris.map { uri ->
                    runCatching { load(uri) }.getOrElse {
                        Attachment(uri.lastPathSegment ?: "файл", note = "не удалось прочитать файл")
                    }
                }
            }
            pending.addAll(loaded)
        }
    }

    fun removePending(a: Attachment) {
        pending.remove(a)
    }

    fun send(rawText: String, frame: Attachment? = null) {
        val s = current() ?: return
        val text = rawText.trim()
        val files = pending.toList() + listOfNotNull(frame)
        if (busy || (text.isEmpty() && files.isEmpty())) return

        s.messages.add(ChatMessage(Role.USER, text, files, animate = true))
        pending.clear()
        s.updatedAt = System.currentTimeMillis()
        if (s.title == "Новый чат") {
            s.title = text.ifEmpty { files.first().name }.take(32)
        }
        persist()
        requestReply(s)
    }

    /** Повторяет последний запрос после ошибки. */
    fun retry() {
        val s = current() ?: return
        if (busy) return
        val last = s.messages.lastOrNull() ?: return
        if (!last.isError) return
        s.messages.removeAt(s.messages.lastIndex)
        requestReply(s)
    }

    private fun requestReply(s: ChatSession) {
        viewModelScope.launch {
            busy = true
            try {
                val reply = ai.reply(s.messages.toList(), model.id, model.label)
                s.messages.add(ChatMessage(Role.AI, reply, animate = true))
                s.updatedAt = System.currentTimeMillis()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                s.messages.add(ChatMessage(Role.AI, friendlyError(e), isError = true, animate = true))
            } finally {
                busy = false
            }
            persist()
        }
    }

    private fun friendlyError(e: Exception): String = when (e) {
        is UnknownHostException, is ConnectException, is SocketTimeoutException ->
            "Нет соединения с интернетом. Проверьте сеть и повторите."
        else -> e.message ?: "Неизвестная ошибка"
    }

    private fun persist() {
        val json = ChatStore.toJson(sessions.toList())
        val ctx = getApplication<Application>()
        writer.execute { ChatStore.write(ctx, userName, json) }
    }

    override fun onCleared() {
        writer.shutdown()
    }

    // ---------- чтение вложений ----------

    private fun load(uri: Uri): Attachment {
        val cr = getApplication<Application>().contentResolver
        val name = cr.query(uri, null, null, null, null)?.use { c ->
            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (c.moveToFirst() && idx >= 0) c.getString(idx) else null
        } ?: uri.lastPathSegment ?: "файл"
        val mime = cr.getType(uri).orEmpty()
        val ext = name.substringAfterLast('.', "").lowercase()

        return when {
            mime.startsWith("image/") ->
                Attachment(name, mime = "image/jpeg", dataB64 = encodeImage(uri))

            mime == "application/pdf" || ext == "pdf" -> {
                val bytes = cr.openInputStream(uri)?.use { it.readBytes() }
                    ?: error("не удалось прочитать файл")
                if (bytes.size > MAX_PDF_BYTES) {
                    Attachment(name, note = "файл больше 8 МБ, передано только имя")
                } else {
                    Attachment(name, mime = "application/pdf", dataB64 = Base64.encodeToString(bytes, Base64.NO_WRAP))
                }
            }

            ext in TEXT_EXTENSIONS || mime.startsWith("text/") -> {
                val t = cr.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
                    .orEmpty()
                    .take(MAX_FILE_CHARS)
                Attachment(name, text = t)
            }

            else -> Attachment(name, note = "формат не поддерживается, передано только имя")
        }
    }

    /** Уменьшает фото, учитывает поворот и кодирует в JPEG base64. */
    private fun encodeImage(uri: Uri): String {
        val cr = getApplication<Application>().contentResolver

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > MAX_IMAGE_SIDE) sample *= 2

        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            ?: error("не удалось прочитать изображение")

        val rotation = cr.openInputStream(uri)?.use { s ->
            when (ExifInterface(s).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        } ?: 0
        val bmp = if (rotation != 0) {
            Bitmap.createBitmap(
                decoded, 0, 0, decoded.width, decoded.height,
                Matrix().apply { postRotate(rotation.toFloat()) }, true
            )
        } else decoded

        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 85, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }
}
