package com.example.datawidget.studio

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class WidgetStorage(private val ctx: Context) {
    private val dir = File(ctx.filesDir, "widget_studio").apply { mkdirs() }
    private val prefs = ctx.getSharedPreferences("studio_v101", Context.MODE_PRIVATE)

    fun apiKey(): String = prefs.getString("gemini_key", "") ?: ""
    fun saveApiKey(key: String) { prefs.edit().putString("gemini_key", key.trim()).apply() }

    fun memoryNotes(): String = prefs.getString("memory_notes", "Minimalist flat dark UI, rounded corners, tabular numerals, no neon glow.") ?: ""
    fun saveMemoryNotes(notes: String) { prefs.edit().putString("memory_notes", notes).apply() }

    fun listWidgets(): List<WidgetRecord> {
        val raw = File(dir, "registry.json").takeIf { it.exists() }?.readText() ?: "[]"
        val arr = JSONArray(raw)
        return (0 until arr.length()).map { fromJson(arr.getJSONObject(it)) }
    }

    fun upsertWidget(w: WidgetRecord) {
        val current = listWidgets().filterNot { it.id == w.id }.toMutableList()
        current.add(0, w)
        val used = ctx.getSharedPreferences("widget_prefs", Context.MODE_PRIVATE).all.values.toSet()
        val keep = (listOf(w) + current.drop(1).sortedByDescending { it.id in used }).take(10).map { it.id }.toSet()
        current.filterNot { it.id in keep }.forEach { File(dir, "widget_${it.id}.html").delete() }
        current.retainAll { it.id in keep }
        val arr = JSONArray().apply { current.forEach { put(toJson(it)) } }
        File(dir, "registry.json").writeText(arr.toString(2))
        File(dir, "widget_${w.id}.html").writeText(WidgetHtmlCompiler.compile(w))
    }

    fun deleteWidget(id: String) {
        val remaining = listWidgets().filterNot { it.id == id }
        val arr = JSONArray().apply { remaining.forEach { put(toJson(it)) } }
        File(dir, "registry.json").writeText(arr.toString(2))
        File(dir, "widget_${id}.html").delete()
    }

    private fun toJson(w: WidgetRecord) = JSONObject().apply {
        put("id", w.id); put("name", w.name); put("version", w.version); put("kind", w.kind)
        put("theme", w.theme); put("headline", w.headline); put("unit", w.unit); put("subtext", w.subtext)
        put("primaryColor", w.primaryColor); put("secondaryColor", w.secondaryColor); put("textColor", w.textColor)
        put("radiusDp", w.radiusDp); put("htmlOverride", w.htmlOverride)
        put("settings", JSONObject().apply {
            put("keepUpdating", w.settings.keepUpdating)
            put("intervalMode", w.settings.intervalMode)
            put("resizableAfterAdd", w.settings.resizableAfterAdd)
            put("allowInternet", w.settings.allowInternet)
            put("rememberSettings", w.settings.rememberSettings)
            put("spanCols", w.settings.spanCols); put("spanRows", w.settings.spanRows)
            put("custom", JSONObject().apply {
                put("seconds", w.settings.custom.seconds); put("minutes", w.settings.custom.minutes)
                put("hours", w.settings.custom.hours); put("days", w.settings.custom.days)
            })
        })
    }

    private fun fromJson(o: JSONObject): WidgetRecord {
        val s = o.optJSONObject("settings") ?: JSONObject()
        val c = s.optJSONObject("custom") ?: JSONObject()
        return WidgetRecord(
            id = o.optString("id"), name = o.optString("name", "Widget"),
            version = o.optString("version", "1.0.1"), kind = o.optString("kind", "tracker"),
            theme = o.optString("theme", "dark"), headline = o.optString("headline", "0.00"),
            unit = o.optString("unit", ""), subtext = o.optString("subtext", ""),
            primaryColor = o.optString("primaryColor", "#ffe53b"),
            secondaryColor = o.optString("secondaryColor", "#ffb800"),
            textColor = o.optString("textColor", "#2a2000"),
            radiusDp = o.optInt("radiusDp", 34), htmlOverride = o.optString("htmlOverride", ""),
            settings = WidgetSettings(
                keepUpdating = s.optBoolean("keepUpdating", false),
                intervalMode = s.optString("intervalMode", "minute"),
                custom = CustomInterval(c.optInt("seconds"), c.optInt("minutes", 15), c.optInt("hours"), c.optInt("days")),
                resizableAfterAdd = s.optBoolean("resizableAfterAdd", true),
                allowInternet = s.optBoolean("allowInternet", false),
                rememberSettings = s.optBoolean("rememberSettings", true),
                spanCols = s.optInt("spanCols", 4), spanRows = s.optInt("spanRows", 2)
            )
        )
    }
}
