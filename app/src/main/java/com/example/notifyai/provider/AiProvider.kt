package com.example.notifyai.provider

import com.example.notifyai.data.AppSettings
import com.example.notifyai.data.Message
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

interface AiProvider {
    fun complete(settings: AppSettings, apiKey: String, messages: List<Message>): String
}

/** OpenAI-compatible chat completion client; works with OpenRouter, OpenAI, and compatible APIs. */
class OpenAiCompatibleProvider : AiProvider {
    override fun complete(settings: AppSettings, apiKey: String, messages: List<Message>): String {
        val url = URL(settings.apiBaseUrl)
        val body = JSONObject().put("model", settings.model).put("messages", JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", settings.systemPrompt))
            messages.forEach { put(JSONObject().put("role", if (it.role == "assistant") "assistant" else "user").put("content", it.content)) }
        }).put("temperature", 0.7)
        val connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 60_000
            doOutput = true
            setRequestProperty("Authorization", "Bearer $apiKey")
            setRequestProperty("Content-Type", "application/json")
            if (settings.provider == "openrouter") {
                setRequestProperty("X-Title", "Notify AI")
            }
        }
        try {
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val payload = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val detail = runCatching { JSONObject(payload).optJSONObject("error")?.optString("message") }.getOrNull()
                throw IOException(detail?.takeIf { it.isNotBlank() } ?: "Provider returned HTTP $code")
            }
            return JSONObject(payload).optJSONArray("choices")?.optJSONObject(0)
                ?.optJSONObject("message")?.optString("content")?.takeIf { it.isNotBlank() }
                ?: throw IOException("The provider returned an empty response.")
        } finally { connection.disconnect() }
    }
}

/** Gemini OpenAI-compatible endpoint adapter; settings URL/model can be changed for API evolution. */
class GeminiProvider : AiProvider {
    override fun complete(settings: AppSettings, apiKey: String, messages: List<Message>): String {
        val endpoint = settings.apiBaseUrl.ifBlank { "https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent" }
            .replace("{model}", settings.model)
        val contents = JSONArray()
        messages.forEach { message ->
            contents.put(JSONObject().put("role", if (message.role == "assistant") "model" else "user")
                .put("parts", JSONArray().put(JSONObject().put("text", message.content))))
        }
        val body = JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", settings.systemPrompt))))
            .put("contents", contents)
        val url = URL("$endpoint?key=${java.net.URLEncoder.encode(apiKey, "UTF-8")}")
        val connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"; connectTimeout = 20_000; readTimeout = 60_000; doOutput = true
            setRequestProperty("Content-Type", "application/json")
        }
        try {
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val payload = (if (code in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val detail = runCatching { JSONObject(payload).optJSONObject("error")?.optString("message") }.getOrNull()
                throw IOException(detail?.takeIf { it.isNotBlank() } ?: "Gemini returned HTTP $code")
            }
            return JSONObject(payload).optJSONArray("candidates")?.optJSONObject(0)
                ?.optJSONObject("content")?.optJSONArray("parts")?.optJSONObject(0)?.optString("text")
                ?.takeIf { it.isNotBlank() } ?: throw IOException("Gemini returned an empty response.")
        } finally { connection.disconnect() }
    }
}

object ProviderRegistry {
    fun forId(id: String): AiProvider = when (id) {
        "gemini" -> GeminiProvider()
        "openrouter", "openai", "custom" -> OpenAiCompatibleProvider()
        else -> OpenAiCompatibleProvider()
    }
}
