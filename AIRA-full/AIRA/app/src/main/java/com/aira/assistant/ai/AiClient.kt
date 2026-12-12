package com.aira.assistant.ai

import com.aira.assistant.settings.AppSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class ChatTurn(val role: String, val content: String)

/**
 * Talks to YOUR backend (see /backend/worker.js), never directly to an AI
 * provider. The provider's secret API key lives only on the backend; the app
 * holds just a revocable app token, stored encrypted.
 */
class AiClient(private val settings: AppSettings) {

    suspend fun chat(
        turns: List<ChatTurn>,
        languageName: String,
        memories: List<String>
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            Result.success(request(turns, languageName, memories))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun request(turns: List<ChatTurn>, languageName: String, memories: List<String>): String {
        val url = URL(settings.backendUrl)
        if (url.protocol != "https") throw IOException("The backend address must start with https://")

        val body = JSONObject()
            .put("language", languageName)
            .put("memories", JSONArray(memories))
            .put(
                "messages",
                JSONArray(turns.map { JSONObject().put("role", it.role).put("content", it.content) })
            )

        val conn = url.openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 15_000
            conn.readTimeout = 45_000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            conn.setRequestProperty("Authorization", "Bearer ${settings.appToken}")
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }

            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()

            if (code == 401) throw IOException("The backend rejected the app token. Check it in Settings.")
            if (code !in 200..299) throw IOException("The AI backend returned an error ($code).")

            val reply = JSONObject(text).optString("reply")
            if (reply.isBlank()) throw IOException("The AI backend sent an empty reply.")
            return reply
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        /** Turns chat messages into alternating user/assistant turns that start with the user. */
        fun toTurns(messages: List<Pair<String, Boolean>>, max: Int = 12): List<ChatTurn> {
            val out = mutableListOf<ChatTurn>()
            for ((text, fromUser) in messages.takeLast(max)) {
                val role = if (fromUser) "user" else "assistant"
                if (out.isEmpty() && role != "user") continue
                if (out.isNotEmpty() && out.last().role == role) {
                    out[out.lastIndex] = out.last().copy(content = out.last().content + "\n" + text)
                } else {
                    out += ChatTurn(role, text)
                }
            }
            return out
        }
    }
}
