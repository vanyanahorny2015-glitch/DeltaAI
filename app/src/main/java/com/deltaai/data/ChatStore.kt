package com.deltaai.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Сохраняет историю чатов в файл, чтобы она переживала перезапуск приложения. */
object ChatStore {
    private fun fileName(user: String) =
        "chats_" + user.lowercase().toByteArray().joinToString("") { "%02x".format(it) } + ".json"

    /** Старая общая история переходит первому вошедшему аккаунту. */
    private fun userFile(context: Context, user: String): File {
        val file = File(context.filesDir, fileName(user))
        val old = File(context.filesDir, "chats.json")
        if (!file.exists() && old.exists()) old.renameTo(file)
        return file
    }

    fun toJson(sessions: List<ChatSession>): String {
        val arr = JSONArray()
        sessions.filter { it.messages.isNotEmpty() }.forEach { s ->
            val msgs = JSONArray()
            s.messages.forEach { m ->
                val atts = JSONArray()
                m.attachments.forEach { a ->
                    val o = JSONObject().put("name", a.name)
                    a.text?.let { o.put("text", it) }
                    a.mime?.let { o.put("mime", it) }
                    a.note?.let { o.put("note", it) }
                    atts.put(o)
                }
                msgs.put(
                    JSONObject()
                        .put("id", m.id)
                        .put("role", m.role.name)
                        .put("text", m.text)
                        .put("error", m.isError)
                        .put("attachments", atts)
                )
            }
            arr.put(JSONObject().put("id", s.id).put("title", s.title).put("updated", s.updatedAt).put("messages", msgs))
        }
        return arr.toString()
    }

    fun write(context: Context, user: String, json: String) {
        try {
            val target = userFile(context, user)
            val tmp = File(context.filesDir, "${target.name}.tmp")
            tmp.writeText(json)
            tmp.renameTo(target)
        } catch (e: Exception) {
            // Не сохранилось: не страшно, попробуем при следующем изменении
        }
    }

    fun load(context: Context, user: String): List<ChatSession> {
        val f = userFile(context, user)
        if (!f.exists()) return emptyList()
        return try {
            val arr = JSONArray(f.readText())
            (0 until arr.length()).map { i ->
                val so = arr.getJSONObject(i)
                val s = ChatSession(so.getString("title"), so.getLong("id"), so.optLong("updated", System.currentTimeMillis()))
                val ms = so.getJSONArray("messages")
                for (j in 0 until ms.length()) {
                    val mo = ms.getJSONObject(j)
                    val ao = mo.optJSONArray("attachments") ?: JSONArray()
                    val atts = (0 until ao.length()).map { k ->
                        val o = ao.getJSONObject(k)
                        val mime = if (o.has("mime")) o.getString("mime") else null
                        Attachment(
                            name = o.getString("name"),
                            text = if (o.has("text")) o.getString("text") else null,
                            mime = mime,
                            note = when {
                                o.has("note") -> o.getString("note")
                                mime != null -> "вложение не сохранилось после перезапуска"
                                else -> null
                            },
                        )
                    }
                    s.messages.add(
                        ChatMessage(
                            role = Role.valueOf(mo.getString("role")),
                            text = mo.getString("text"),
                            attachments = atts,
                            isError = mo.optBoolean("error", false),
                            id = mo.getLong("id"),
                        )
                    )
                }
                s
            }
        } catch (e: Exception) {
            emptyList()
        }
    }
}
