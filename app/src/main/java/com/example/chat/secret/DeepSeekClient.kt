package com.example.chat.secret

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

/** Ошибка HTTP от DeepSeek API (код + сообщение из JSON, если есть). */
class DeepSeekException(
    val statusCode: Int,
    val apiMessage: String?
) : IOException(apiMessage ?: "HTTP $statusCode")

/**
 * Минимальный клиент DeepSeek Chat Completions API (OpenAI-совместимый).
 * Ключ передаётся только в заголовке Authorization и нигде не логируется.
 */
object DeepSeekClient {
    private const val ENDPOINT = "https://api.deepseek.com/chat/completions"
    private const val MAX_CONTEXT_MESSAGES = 24

    private const val SYSTEM_PROMPT =
        "Ты — умный и дружелюбный ассистент, встроенный в секретный чат музыкального плеера BADPLAYER. " +
            "Отвечай на языке пользователя, по делу и без лишних формальностей."

    suspend fun chat(
        apiKey: String,
        model: String,
        history: List<ChatMessage>
    ): String = withContext(Dispatchers.IO) {
        val messages = JSONArray()
        messages.put(JSONObject().put("role", "system").put("content", SYSTEM_PROMPT))
        history.takeLast(MAX_CONTEXT_MESSAGES).forEach { message ->
            if (message.role == "user" || message.role == "assistant") {
                messages.put(
                    JSONObject()
                        .put("role", message.role)
                        .put("content", message.content)
                )
            }
        }
        val body = JSONObject().apply {
            put("model", model.ifBlank { SecretStore.DEFAULT_MODEL })
            put("messages", messages)
            put("stream", false)
        }.toString().toByteArray(StandardCharsets.UTF_8)

        val connection = URL(ENDPOINT).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 15_000
            connection.readTimeout = 120_000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("Authorization", "Bearer ${apiKey.trim()}")
            connection.setFixedLengthStreamingMode(body.size)
            connection.connect()
            connection.outputStream.use { it.write(body) }

            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = try {
                stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            } catch (_: Exception) {
                null
            }.orEmpty()

            if (code !in 200..299) {
                val apiMessage = try {
                    JSONObject(text).optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
                } catch (_: Exception) {
                    null
                }
                throw DeepSeekException(code, apiMessage)
            }

            val json = try {
                JSONObject(text)
            } catch (_: Exception) {
                throw IOException("Некорректный ответ сервера")
            }
            val message = json.optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
            val content = message?.optString("content")?.trim().orEmpty()
            if (content.isNotEmpty()) return@withContext content
            val reasoning = message?.optString("reasoning_content")?.trim().orEmpty()
            if (reasoning.isNotEmpty()) reasoning else throw IOException("Пустой ответ")
        } finally {
            connection.disconnect()
        }
    }
}
