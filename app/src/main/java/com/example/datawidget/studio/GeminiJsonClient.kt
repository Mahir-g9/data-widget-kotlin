package com.example.datawidget.studio

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

object GeminiJsonClient {
    private const val MODEL = "gemini-3.5-flash-lite"
    private const val ENDPOINT = "https://generativelanguage.googleapis.com/v1beta/models/$MODEL:generateContent"

    fun generateWidgetJson(apiKey: String, prompt: String, memoryNotes: String, base64Sketch: String? = null, mimeType: String = "image/png"): Result<String> = runCatching {
        val parts = JSONArray().apply {
            put(JSONObject().put("text", "Memory: $memoryNotes\nRequest: $prompt"))
            if (!base64Sketch.isNullOrBlank()) {
                put(JSONObject().put("inlineData", JSONObject().put("mimeType", mimeType).put("data", base64Sketch)))
            }
        }
        val body = JSONObject().apply {
            put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text",
                "Return ONLY valid widget.json with keys: id,name,version,kind,theme,headline,unit,subtext,primaryColor,secondaryColor,textColor,radiusDp. Minimalist hierarchy, rounded corners, no markdown."
            ))))
            put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
            put("generationConfig", JSONObject().put("responseMimeType", "application/json"))
        }
        val conn = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("x-goog-api-key", apiKey.trim())
        }
        OutputStreamWriter(conn.outputStream).use { it.write(body.toString()); it.flush() }
        val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
        val text = BufferedReader(InputStreamReader(stream)).use { it.readText() }
        check(conn.responseCode in 200..299) { "HTTP ${conn.responseCode}: $text" }
        val root = JSONObject(text)
        val candParts = root.getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts")
        candParts.getJSONObject(0).getString("text")
    }
}
