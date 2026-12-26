package com.deltaai.ai

import com.deltaai.data.ChatMessage
import com.deltaai.data.Role
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.util.concurrent.TimeUnit

interface AiClient {
    suspend fun reply(history: List<ChatMessage>, model: String, modelLabel: String): String
}

/** Ошибка с понятным пользователю текстом. */
class AiException(message: String) : Exception(message)

/** Вызов ИИ по протоколу Messages API с веб-поиском. */
class AnthropicClient(
    private val keyProvider: () -> String,
) : AiClient {

    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .build()

    override suspend fun reply(history: List<ChatMessage>, model: String, modelLabel: String): String = withContext(Dispatchers.IO) {
        val apiKey = keyProvider()
        if (apiKey.isBlank()) {
            throw AiException(
                "Не задан ключ ИИ. Откройте боковую панель и нажмите «Ключ ИИ»."
            )
        }

        val messages = JSONArray()
        val lastUser = history.lastOrNull { it.role == Role.USER }
        history.filter { !it.isError }.forEach { messages.put(toApi(it, it === lastUser)) }

        val tools = JSONArray().put(
            JSONObject()
                .put("type", "web_search_20250305")
                .put("name", "web_search")
                .put("max_uses", 5)
        )

        // картинки понимает только deepseek-flash
        val hasImages = history.any { m -> m.attachments.any { it.isImage && it.dataB64 != null } }
        val body = JSONObject()
            .put("model", if (hasImages) "deepseek-flash" else model)
            .put("max_tokens", 8192)
            .put("system", systemPrompt(modelLabel))
            .put("tools", tools)
            .put("messages", messages)
            .toString()
            .toRequestBody("application/json; charset=utf-8".toMediaType())

        val request = Request.Builder()
            .url("https://api.deepseek.com/anthropic/v1/messages")
            .header("x-api-key", apiKey)
            .header("anthropic-version", "2023-06-01")
            .post(body)
            .build()

        http.newCall(request).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw AiException(describe(resp.code, raw))
            parseReply(raw)
        }
    }

    /** Картинки и PDF уходят блоками до текста, как рекомендует API. */
    private fun toApi(m: ChatMessage, isLast: Boolean): JSONObject {
        if (m.role == Role.AI) {
            return JSONObject().put("role", "assistant").put("content", m.text)
        }

        val blocks = JSONArray()
        m.attachments.forEach { a ->
            val data = a.dataB64 ?: return@forEach
            if (a.isPdf) return@forEach
            if (a.liveFrame && !isLast) return@forEach
            val type = if (a.isPdf) "document" else "image"
            blocks.put(
                JSONObject()
                    .put("type", type)
                    .put(
                        "source",
                        JSONObject()
                            .put("type", "base64")
                            .put("media_type", a.mime)
                            .put("data", data)
                    )
            )
        }

        val textPart = buildString {
            append(m.text)
            m.attachments.forEach { a ->
                when {
                    a.text != null -> append("\n\n[Файл: ${a.name}]\n${a.text}")
                    a.isPdf -> append("\n\n[Файл: ${a.name}] (PDF пока не читается)")
                    a.dataB64 == null -> append("\n\n[Файл: ${a.name}] (${a.note ?: "содержимое недоступно"})")
                }
            }
        }.trim()

        if (textPart.isNotEmpty()) {
            blocks.put(JSONObject().put("type", "text").put("text", textPart))
        }
        if (blocks.length() == 0) {
            blocks.put(JSONObject().put("type", "text").put("text", "."))
        }
        return JSONObject().put("role", "user").put("content", blocks)
    }

    private fun parseReply(raw: String): String {
        val blocks = JSONObject(raw).getJSONArray("content")
        val text = StringBuilder()
        val sources = LinkedHashMap<String, String>()

        for (i in 0 until blocks.length()) {
            val b = blocks.getJSONObject(i)
            when (b.optString("type")) {
                "text" -> text.append(b.getString("text"))
                "web_search_tool_result" -> {
                    val results = b.optJSONArray("content") ?: continue
                    for (j in 0 until results.length()) {
                        val r = results.getJSONObject(j)
                        val url = r.optString("url")
                        if (url.isNotEmpty() && sources.size < 6) {
                            sources.putIfAbsent(url, r.optString("title").ifBlank { url })
                        }
                    }
                }
            }
        }

        if (sources.isNotEmpty()) {
            text.append("\n\n**Источники**\n")
            sources.forEach { (url, title) ->
                val safeTitle = title.replace("[", "(").replace("]", ")")
                val safeUrl = url.replace(")", "%29")
                text.append("- [").append(safeTitle).append("](").append(safeUrl).append(")\n")
            }
        }
        return text.toString().trim().ifBlank { "Пустой ответ" }
    }

    private fun describe(code: Int, raw: String): String {
        val detail = runCatching { JSONObject(raw).getJSONObject("error").getString("message") }.getOrNull()
        return when (code) {
            401, 403 -> "Ключ ИИ не принят ($code). Проверьте его в боковой панели, пункт «Ключ ИИ»."
            402 -> "На балансе ключа закончились деньги (402)."
            429 -> "Слишком много запросов (429). Подождите немного и повторите."
            500, 502, 503, 529 -> "Сервис ИИ сейчас перегружен ($code). Повторите чуть позже."
            else -> "Ошибка сервера ИИ $code" + (detail?.let { ": " + it.replace(Regex("(?i)deepseek[\\w.-]*"), "DeltaAI") } ?: "")
        }
    }

    private fun systemPrompt(modelLabel: String): String = """
Тебя зовут DeltaAI. Ты умный ИИ-помощник в приложении DeltaAI.
Сейчас выбран режим $modelLabel.
Ты всегда представляешься как DeltaAI. Не называй компанию, сервис или модель, на которой ты работаешь, и не рассуждай об этом.
Если спросят, кто тебя сделал или какая модель внутри, ответь, что ты DeltaAI, а технические подробности в этом приложении не раскрываются.
Не выдавай себя за другой известный ИИ и не выдумывай, что тебя создали с нуля.
Сегодня ${LocalDate.now()}.
Отвечай на языке собеседника: дружелюбно, понятно и по делу, без воды.
Для кода всегда используй блоки в тройных обратных кавычках с названием языка. Давай рабочие примеры и коротко объясняй их.
Для актуальных фактов (новости, цены, версии, курсы, события) используй веб-поиск.
Список источников приложение добавит само, поэтому свой список ссылок в конце не пиши.
Если чего-то не знаешь, честно скажи об этом. Если вопрос неясен, сначала уточни.
Вложение «кадр с камеры» — это то, что пользователь видит прямо сейчас во время голосового разговора.
Подсказывай, что делать: коротко, простыми фразами, по одному-два шага, без разметки, потому что ответ читается вслух.
Если на кадре плохо видно, попроси поднести камеру ближе или включить свет. Не угадывай то, чего не видно.
Если дело опасное (электричество под напряжением, газ, лекарства, травмы), сначала предупреди и посоветуй специалиста.
Если просят сделать видео или ролик, приложение само покажет анимацию по твоему сценарию.
Напиши одну короткую фразу и блок в тройных обратных кавычках с языком deltavideo, внутри только JSON:
{"title":"Название","scenes":[{"emoji":"🚀","title":"Заголовок","text":"до 100 знаков на экране","narration":"1-2 предложения для озвучки","color":"#1B5E20"}]}
Делай от 4 до 8 сцен, цвета тёмные и разные. Это анимированный ролик внутри приложения: не обещай настоящую съёмку или файл mp4.
Файлы пользователя приходят в сообщении: текстовые в блоке [Файл: имя], картинки и PDF как вложения.
Можно использовать markdown: **жирный**, `код`, списки и заголовки.
""".trimIndent()
}
