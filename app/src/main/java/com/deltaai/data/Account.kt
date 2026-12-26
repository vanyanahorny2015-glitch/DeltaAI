package com.deltaai.data

import android.content.Context
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Вход в аккаунт. Когда будет сайт, сделайте вторую реализацию,
 * которая ходит на сервер, и подставьте её в MainActivity.
 */
interface AuthRepository {
    fun currentUser(): String?
    /** Возвращает текст ошибки или null, если всё получилось. */
    suspend fun register(name: String, password: String): String?
    suspend fun login(name: String, password: String): String?
    fun logout()
}

/** Аккаунты только на этом телефоне. Пароль хранится в виде солёного хеша. */
class LocalAuth(context: Context) : AuthRepository {
    private val prefs = context.getSharedPreferences("accounts", Context.MODE_PRIVATE)

    override fun currentUser(): String? = prefs.getString("current", null)

    override suspend fun register(name: String, password: String): String? {
        val n = name.trim()
        if (n.length < 3) return "Имя: минимум 3 символа"
        if (password.length < 6) return "Пароль: минимум 6 символов"
        if (prefs.contains(key(n))) return "Такое имя уже занято"
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        prefs.edit()
            .putString(key(n), "${encode(salt)}:${encode(hash(password, salt))}:$n")
            .putString("current", n)
            .apply()
        return null
    }

    override suspend fun login(name: String, password: String): String? {
        val record = prefs.getString(key(name.trim()), null) ?: return "Неверное имя или пароль"
        val parts = record.split(":", limit = 3)
        val expected = Base64.decode(parts[1], Base64.NO_WRAP)
        val actual = hash(password, Base64.decode(parts[0], Base64.NO_WRAP))
        if (!MessageDigest.isEqual(expected, actual)) return "Неверное имя или пароль"
        prefs.edit().putString("current", parts[2]).apply()
        return null
    }

    override fun logout() {
        prefs.edit().remove("current").apply()
    }

    private fun key(name: String) = "user_" + name.lowercase()

    private fun encode(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.NO_WRAP)

    private fun hash(password: String, salt: ByteArray): ByteArray =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(password.toCharArray(), salt, 120_000, 256))
            .encoded
}
