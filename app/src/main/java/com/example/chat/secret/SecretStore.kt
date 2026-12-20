package com.example.chat.secret

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Одно сообщение секретного чата. */
data class ChatMessage(
    val role: String,
    val content: String
)

/**
 * Локальное хранилище секретного чата: хэш пароля, ключ DeepSeek API,
 * выбранная модель и история переписки. Всё лежит только во внутреннем
 * хранилище приложения (отдельный SharedPreferences + файл в filesDir).
 */
object SecretStore {
    private const val PREFS = "secret_chat"
    private const val KEY_PASSWORD_HASH = "password_hash"
    private const val KEY_PASSWORD_SALT = "password_salt"
    private const val KEY_API_KEY = "api_key"
    private const val KEY_MODEL = "model"
    private const val HISTORY_FILE = "secret_chat_history.json"

    private const val PBKDF2_ITERATIONS = 100_000
    private const val HASH_BITS = 256
    private const val HISTORY_LIMIT = 200

    const val DEFAULT_MODEL = "deepseek-chat"
    const val MODEL_CHAT = "deepseek-chat"
    const val MODEL_REASONER = "deepseek-reasoner"
    const val MIN_PASSWORD_LENGTH = 4

    private lateinit var prefs: SharedPreferences
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
        prefs = appContext!!.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    }

    private fun ensurePrefs(context: Context? = null): SharedPreferences {
        if (!::prefs.isInitialized) {
            val ctx = (context ?: appContext)?.applicationContext
                ?: throw IllegalStateException("SecretStore не инициализирован")
            appContext = ctx
            prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        }
        return prefs
    }

    // ===== Пароль =====

    fun hasPassword(context: Context? = null): Boolean =
        !ensurePrefs(context).getString(KEY_PASSWORD_HASH, null).isNullOrBlank()

    fun setPassword(password: String, context: Context? = null) {
        val p = ensurePrefs(context)
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = derive(password, salt)
        p.edit()
            .putString(KEY_PASSWORD_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString(KEY_PASSWORD_HASH, Base64.encodeToString(hash, Base64.NO_WRAP))
            .apply()
    }

    fun verifyPassword(password: String, context: Context? = null): Boolean {
        val p = ensurePrefs(context)
        val saltText = p.getString(KEY_PASSWORD_SALT, null) ?: return false
        val hashText = p.getString(KEY_PASSWORD_HASH, null) ?: return false
        return try {
            val salt = Base64.decode(saltText, Base64.NO_WRAP)
            val expected = Base64.decode(hashText, Base64.NO_WRAP)
            val actual = derive(password, salt)
            MessageDigest.isEqual(expected, actual)
        } catch (_: Exception) {
            false
        }
    }

    private fun derive(password: String, salt: ByteArray): ByteArray {
        return try {
            val spec = PBEKeySpec(password.toCharArray(), salt, PBKDF2_ITERATIONS, HASH_BITS)
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).encoded
        } catch (_: Exception) {
            // Резервный вариант, если криптопровайдер недоступен.
            val digest = MessageDigest.getInstance("SHA-256")
            var data = salt + password.toByteArray(Charsets.UTF_8)
            repeat(10_000) {
                digest.reset()
                data = digest.digest(data)
            }
            data
        }
    }

    // ===== Настройки DeepSeek =====

    fun apiKey(context: Context? = null): String =
        ensurePrefs(context).getString(KEY_API_KEY, "").orEmpty()

    fun setApiKey(value: String, context: Context? = null) {
        ensurePrefs(context).edit().putString(KEY_API_KEY, value.trim()).apply()
    }

    fun model(context: Context? = null): String =
        ensurePrefs(context).getString(KEY_MODEL, DEFAULT_MODEL)?.takeIf { it.isNotBlank() } ?: DEFAULT_MODEL

    fun setModel(value: String, context: Context? = null) {
        ensurePrefs(context).edit().putString(KEY_MODEL, value.ifBlank { DEFAULT_MODEL }).apply()
    }

    // ===== История переписки =====

    fun loadHistory(context: Context? = null): List<ChatMessage> {
        val ctx = (context ?: appContext)?.applicationContext ?: return emptyList()
        val file = File(ctx.filesDir, HISTORY_FILE)
        if (!file.exists()) return emptyList()
        return try {
            val array = JSONArray(file.readText(Charsets.UTF_8))
            (0 until array.length()).mapNotNull { index ->
                val obj = array.optJSONObject(index) ?: return@mapNotNull null
                val role = obj.optString("role")
                val content = obj.optString("content")
                if ((role == "user" || role == "assistant") && content.isNotBlank()) {
                    ChatMessage(role, content)
                } else {
                    null
                }
            }.takeLast(HISTORY_LIMIT)
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveHistory(messages: List<ChatMessage>, context: Context? = null) {
        val ctx = (context ?: appContext)?.applicationContext ?: return
        val array = JSONArray()
        messages.takeLast(HISTORY_LIMIT).forEach { message ->
            array.put(JSONObject().put("role", message.role).put("content", message.content))
        }
        try {
            File(ctx.filesDir, HISTORY_FILE).writeText(array.toString(), Charsets.UTF_8)
        } catch (_: Exception) {
        }
    }

    fun clearHistory(context: Context? = null) {
        val ctx = (context ?: appContext)?.applicationContext ?: return
        try {
            File(ctx.filesDir, HISTORY_FILE).writeText("[]", Charsets.UTF_8)
        } catch (_: Exception) {
        }
    }
}
