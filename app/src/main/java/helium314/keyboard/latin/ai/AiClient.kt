// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.ai

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Minimal client for OpenAI-compatible chat completion APIs (Groq, Gemini, OpenRouter, OpenAI, ...). */
object AiClient {
    private val mainHandler = Handler(Looper.getMainLooper())

    fun complete(context: Context, system: String, user: String, onResult: (Result<String>) -> Unit) {
        val baseUrl = AiConfig.baseUrl(context)
        val apiKey = AiConfig.apiKey(context)
        val model = AiConfig.model(context)
        Thread {
            val result = runCatching { request(baseUrl, apiKey, model, system, user) }
            mainHandler.post { onResult(result) }
        }.start()
    }

    private fun request(baseUrl: String, apiKey: String, model: String, system: String, user: String): String {
        val body = JSONObject()
            .put("model", model)
            .put("temperature", 0.7)
            .put("messages", JSONArray()
                .put(JSONObject().put("role", "system").put("content", system))
                .put(JSONObject().put("role", "user").put("content", user)))
        if (model.contains("gpt-oss")) body.put("reasoning_effort", "low")

        val conn = URL("$baseUrl/chat/completions").openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 15000
            conn.readTimeout = 60000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            conn.setRequestProperty("Authorization", "Bearer $apiKey")
            conn.setRequestProperty("User-Agent", "AIKeyboard/1.0")
            conn.setRequestProperty("HTTP-Referer", "https://github.com/HeliBorg/HeliBoard")
            conn.setRequestProperty("X-Title", "AI Keyboard")
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            if (code !in 200..299) {
                val msg = runCatching { JSONObject(text).getJSONObject("error").optString("message") }.getOrNull()
                throw RuntimeException("HTTP $code: ${msg?.takeIf { it.isNotBlank() } ?: text.take(200)}")
            }
            val content = JSONObject(text).getJSONArray("choices").getJSONObject(0)
                .getJSONObject("message").optString("content")
            return clean(content)
        } finally {
            conn.disconnect()
        }
    }

    /** remove reasoning blocks and wrapping quotes some models add */
    private fun clean(s: String): String {
        var t = s.replace(Regex("(?s)<think>.*?</think>"), "").trim()
        if (t.length >= 2 && ((t.startsWith("\"") && t.endsWith("\"")) || (t.startsWith("«") && t.endsWith("»"))))
            t = t.substring(1, t.length - 1).trim()
        return t
    }
}
