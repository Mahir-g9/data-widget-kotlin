package com.example.datawidget

import android.app.Activity
import android.app.AlertDialog
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.text.InputType
import android.util.Base64
import android.view.Gravity
import android.view.View
import android.webkit.WebView
import android.widget.*
import androidx.core.widget.doAfterTextChanged
import com.example.datawidget.studio.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

class MainActivity : Activity() {
    private val store by lazy { WidgetStorage(this) }
    private val chatFile by lazy { File(filesDir, "chat.json") }
    private var onHome = true
    private var onChat = false
    private var busy = false
    private var attach: JSONObject? = null
    private var attachName = ""
    private var draft = ""
    private var liveText = ""
    private var live: TextView? = null
    private var scroll: ScrollView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (store.apiKey().isEmpty()) contentResolver.persistedUriPermissions.firstOrNull()?.let { restore(it.uri) }
        home()
    }

    override fun onBackPressed() {
        if (onHome) super.onBackPressed() else home()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun shape(color: String) = GradientDrawable().apply {
        setColor(Color.parseColor(color))
        cornerRadius = dp(16).toFloat()
    }
    private fun label(value: String, size: Float = 16f) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(Color.WHITE)
        setPadding(dp(12), dp(10), dp(12), dp(10))
    }
    private fun button(value: String, color: String = "#23262F", action: (View) -> Unit) = label(value).apply {
        gravity = Gravity.CENTER
        background = shape(color)
        setOnClickListener { action(it) }
        decorate(this, value)
    }
    private fun iconText(res: Int, name: String): CharSequence {
        val icon = getDrawable(res)!!
        icon.setBounds(0, 0, dp(22), dp(22))
        val out = android.text.SpannableString(if (name.isEmpty()) " " else "  $name")
        out.setSpan(android.text.style.ImageSpan(icon), 0, 1, 0)
        return out
    }
    private fun decorate(view: TextView, value: String) {
        val (res, name) = when (value) {
            "API key" -> R.drawable.ic_key_round to "API key"
            "\u2726 AI" -> R.drawable.ic_sparkles to "AI"
            "\u22EE" -> R.drawable.ic_ellipsis_vertical to ""
            "\u2190" -> R.drawable.ic_arrow_left to ""
            "Clear" -> R.drawable.ic_eraser to ""
            "+" -> R.drawable.ic_paperclip to ""
            "\u2713" -> R.drawable.ic_check to ""
            "Send" -> R.drawable.ic_send to ""
            else -> return
        }
        view.text = iconText(res, name)
        view.contentDescription = value
    }
    private fun lp(w: Int, h: Int, weight: Float = 0f) = LinearLayout.LayoutParams(w, h, weight).apply {
        setMargins(dp(4), dp(4), dp(4), dp(4))
    }
    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun screen() = column().apply {
        setBackgroundColor(Color.parseColor("#0B0D12"))
        setPadding(dp(12), dp(12), dp(12), dp(12))
    }
    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    private fun confirm(message: String, yes: () -> Unit) {
        AlertDialog.Builder(this).setMessage(message)
            .setPositiveButton("Yes") { _, _ -> yes() }
            .setNegativeButton("No", null).show()
    }

    private fun home() {
        onHome = true
        editId = null
        Slots.sync(this)
        onChat = false
        live = null
        val root = screen()
        val top = LinearLayout(this)
        top.addView(label("widcat", 26f), lp(0, -2, 1f))
        top.addView(button("API key") { keySettings() }, lp(-2, -2))
        root.addView(nav(0))
        root.addView(top)
        val list = column()
        val widgets = runCatching { Slots.newest(this) }.getOrDefault(emptyList())
        if (widgets.isEmpty()) list.addView(label("No widgets yet. Tap AI to make one."))
        for (w in widgets) {
            val card = LinearLayout(this).apply { background = shape("#171A22") }
            card.addView(button(w.name + "\n" + Slots.date(this, w.id), "#171A22") { preview(w) }, lp(0, -2, 1f))
            card.addView(button("\u22EE", "#171A22") { more(it, w) }, lp(-2, -2))
            list.addView(card, lp(-1, -2))
        }
        root.addView(ScrollView(this).apply { addView(list) }, lp(-1, 0, 1f))
        root.addView(button("\u2726 AI", "#5B6CFF") { chat() }, lp(-1, -2))
        setContentView(root)
    }

    private fun nav(active: Int): LinearLayout {
        val bar = LinearLayout(this)
        listOf("Home", "Create", "Preview").forEachIndexed { i, name ->
            bar.addView(button(name, if (i == active) "#5B6CFF" else "#23262F") {
                when (i) { 0 -> home(); 1 -> make(); else -> phone() }
            }, lp(0, -2, 1f))
        }
        return bar
    }

    private fun phone() {
        onHome = false
        onChat = false
        live = null
        val root = screen()
        root.addView(nav(2))
        val draftItem = draftWidget("draft")
        val widgets = store.listWidgets() + listOfNotNull(draftItem)
        val view = PhoneView(this, widgets.associateBy { it.id })
        root.addView(view, LinearLayout.LayoutParams(dp(280), 0, 1f).apply { gravity = Gravity.CENTER_HORIZONTAL })
        root.addView(button("Add widget to phone", "#5B6CFF") {
            if (widgets.isEmpty()) toast("Create a widget first")
            else AlertDialog.Builder(this)
                .setItems(widgets.map { it.name }.toTypedArray()) { _, i -> view.add(widgets[i].id) }.show()
        }, lp(-1, -2))
        setContentView(root)
        if (draftItem != null) view.placeDraft()
    }

    private var editId: String? = null

    private fun draftPrefs() = getSharedPreferences(if (editId == null) "create_draft" else "edit_draft", MODE_PRIVATE)

    private fun openEditor(w: WidgetRecord) {
        editId = w.id
        val source = WidgetHtmlCompiler.compile(w)
        val inner = Regex("(?s)<div style='height:100vh;.*?border-radius:\\d+px'>(.*)</div></body>$")
            .find(source)?.groupValues?.get(1)
        val c = w.settings.custom
        draftPrefs().edit().clear()
            .putString("html", inner ?: source)
            .putBoolean("raw", inner == null)
            .putString("title", w.name)
            .putString("sx", w.settings.spanCols.toString())
            .putString("sy", w.settings.spanRows.toString())
            .putString("sec", c.seconds.toString())
            .putString("min", c.minutes.toString())
            .putString("hour", c.hours.toString())
            .putString("day", c.days.toString())
            .putBoolean("light", w.theme == "light")
            .putString("radius", w.radiusDp.toString())
            .putBoolean("clear", source.contains("background:transparent;border-radius"))
            .putBoolean("js", !source.contains("script-src 'none'"))
            .putBoolean("confirm", getSharedPreferences("widget_cfg", MODE_PRIVATE).getBoolean("confirm_${w.id}", true))
            .apply()
        make()
    }

    private fun commit(): String? {
        val id = editId ?: System.currentTimeMillis().toString()
        val widget = draftWidget(id)
        if (widget == null) {
            toast("Enter some HTML first")
            return null
        }
        store.upsertWidget(widget)
        getSharedPreferences("widget_cfg", MODE_PRIVATE).edit()
            .putBoolean("confirm_$id", draftPrefs().getBoolean("confirm", true)).apply()
        refresh()
        return id
    }

    private fun draftWidget(id: String): WidgetRecord? {
        val d = draftPrefs()
        val code = d.getString("html", "").orEmpty()
        if (code.isBlank()) return null
        fun num(key: String, start: Int) = d.getString(key, null)?.toIntOrNull() ?: start
        val light = d.getBoolean("light", false)
        val radius = num("radius", 16).coerceIn(0, 60)
        val bg = if (d.getBoolean("clear", false)) "transparent" else if (light) "#ECEEF3" else "#171A22"
        val fg = if (light) "#14161C" else "#F4F5F8"
        val csp = if (d.getBoolean("js", true)) ""
            else "<meta http-equiv=\"Content-Security-Policy\" content=\"script-src 'none'\">"
        val html = csp + "<meta name='viewport' content='width=device-width,initial-scale=1'>" +
            "<body style='margin:0;background:transparent'><div style='height:100vh;overflow:hidden;" +
            "font-family:sans-serif;color:$fg;background:$bg;border-radius:${radius}px'>$code</div></body>"
        return WidgetRecord(
            id = id,
            name = d.getString("title", "").orEmpty().ifBlank { "My widget" },
            theme = if (light) "light" else "dark",
            radiusDp = radius,
            htmlOverride = if (d.getBoolean("raw", false)) code else html,
            settings = WidgetSettings(
                custom = CustomInterval(num("sec", 0), num("min", 30), num("hour", 0), num("day", 0)),
                spanCols = num("sx", 4).coerceIn(1, 4),
                spanRows = num("sy", 2).coerceIn(1, 6)
            )
        )
    }

    private fun draftSettings() {
        val d = draftPrefs()
        val form = column()
        val saves = mutableListOf<() -> Unit>()
        val edit = d.edit()
        fun field(key: String, title: String, start: String, number: Boolean = true) {
            val input = EditText(this).apply {
                if (number) inputType = InputType.TYPE_CLASS_NUMBER
                setText(d.getString(key, start))
            }
            form.addView(label(title, 14f))
            form.addView(input)
            saves.add { edit.putString(key, input.text.toString()) }
        }
        fun check(key: String, title: String, start: Boolean) {
            val box = CheckBox(this).apply {
                text = title
                isChecked = d.getBoolean(key, start)
            }
            form.addView(box)
            saves.add { edit.putBoolean(key, box.isChecked) }
        }
        field("title", "Title", "My widget", false)
        field("sx", "Width in columns (1-4)", "4")
        field("sy", "Height in rows (1-6)", "2")
        field("sec", "Refresh: seconds", "0")
        field("min", "Refresh: minutes", "30")
        field("hour", "Refresh: hours", "0")
        field("day", "Refresh: days", "0")
        check("light", "Light theme (off = dark_flat)", false)
        field("radius", "Corner radius (dp)", "16")
        check("clear", "Transparent background", false)
        check("js", "JavaScript enabled", true)
        check("confirm", "Confirm before AI overwrites", true)
        AlertDialog.Builder(this).setTitle("Settings")
            .setView(ScrollView(this).apply { addView(form) })
            .setPositiveButton("Save") { _, _ ->
                saves.forEach { it() }
                edit.apply()
            }
            .setNegativeButton("Cancel", null).show()
    }

    private fun make() {
        onHome = false
        onChat = false
        live = null
        val d = draftPrefs()
        val root = screen()
        root.addView(nav(1))
        val code = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            gravity = Gravity.TOP
            hint = "Paste or write HTML"
            setText(d.getString("html", ""))
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
            doAfterTextChanged { d.edit().putString("html", it.toString()).apply() }
        }
        root.addView(code, lp(-1, 0, 1f))
        root.addView(button("Settings") { draftSettings() }, lp(-1, -2))
        if (editId == null) {
            root.addView(button("Create widget", "#5B6CFF") {
                if (commit() != null) {
                    draftPrefs().edit().clear().apply()
                    toast("Widget created")
                    home()
                }
            }, lp(-1, -2))
        } else {
            val bar = LinearLayout(this)
            bar.addView(button("Save", "#5B6CFF") { if (commit() != null) toast("Saved") }, lp(0, -2, 1f))
            bar.addView(button("Upload to Home") { commit()?.let { addHome(it) } }, lp(0, -2, 1f))
            root.addView(bar)
        }
        setContentView(root)
    }

    private fun more(anchor: View, w: WidgetRecord) {
        PopupMenu(this, anchor).apply {
            listOf(R.drawable.ic_square_plus to "Add to Home Screen", R.drawable.ic_code to "Edit Code",
                R.drawable.ic_pencil to "Rename", R.drawable.ic_trash_2 to "Delete")
                .forEachIndexed { i, item -> menu.add(0, i, 0, iconText(item.first, item.second)) }
            setOnMenuItemClickListener {
                when (it.itemId) {
                    0 -> addHome(w.id)
                    1 -> openEditor(w)
                    2 -> edit("Rename", w.name) { name -> save(w.copy(name = name.ifBlank { w.name })) }
                    else -> confirm("Delete ${w.name}?") {
                        store.deleteWidget(w.id)
                        refresh()
                        home()
                    }
                }
                true
            }
            show()
        }
    }

    private fun edit(title: String, value: String, done: (String) -> Unit) {
        val input = EditText(this).apply { setText(value) }
        AlertDialog.Builder(this).setTitle(title).setView(input)
            .setPositiveButton("Save") { _, _ -> done(input.text.toString()) }
            .setNegativeButton("Cancel", null).show()
    }

    private fun save(w: WidgetRecord) {
        store.upsertWidget(w)
        refresh()
        home()
    }

    private fun preview(w: WidgetRecord) {
        val web = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.blockNetworkLoads = true
            loadDataWithBaseURL(null, WidgetHtmlCompiler.compile(w), "text/html", "utf-8", null)
        }
        val box = FrameLayout(this)
        box.addView(web, FrameLayout.LayoutParams(720, 420, Gravity.CENTER))
        AlertDialog.Builder(this).setTitle(w.name).setView(box)
            .setPositiveButton("Add to Home") { _, _ -> addHome(w.id) }
            .setNegativeButton("Close", null).show()
    }

    private fun widgetIds() = Slots.ids(this)

    private fun refresh() {
        Slots.sync(this)
        sendBroadcast(Intent(this, DataWidgetProvider::class.java)
            .setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, widgetIds()))
    }

    private fun addHome(id: String) {
        val prefs = getSharedPreferences("widget_prefs", MODE_PRIVATE)
        val edit = prefs.edit()
        widgetIds().filter { !prefs.contains("w_$it") }.forEach { edit.putString("w_$it", "") }
        edit.putString("pending", id).apply()
        val manager = AppWidgetManager.getInstance(this)
        if (Build.VERSION.SDK_INT >= 26 && manager.isRequestPinAppWidgetSupported) {
            manager.requestPinAppWidget(ComponentName(this, DataWidgetProvider::class.java), null, null)
        }
        toast("If nothing appears: long-press home screen > Widgets > widcat")
    }

    private fun history(): List<JSONObject> = runCatching {
        val all = JSONArray(chatFile.readText())
        val limit = System.currentTimeMillis() - 7L * 86400000L
        (0 until all.length()).map { all.getJSONObject(it) }.filter { it.getLong("time") > limit }
    }.getOrDefault(emptyList())

    private fun remember(role: String, value: String) {
        val all = history() + JSONObject().put("r", role).put("t", value).put("time", System.currentTimeMillis())
        chatFile.writeText(JSONArray(all).toString())
    }

    private fun bubble(list: LinearLayout, role: String, value: String): TextView {
        val view = label(value)
        view.background = shape(if (role == "user") "#2D3563" else "#171A22")
        view.setTextIsSelectable(true)
        list.addView(view, lp(-1, -2))
        return view
    }

    private fun bottom() {
        scroll?.post { scroll?.fullScroll(View.FOCUS_DOWN) }
    }

    private fun chat() {
        onHome = false
        onChat = true
        live = null
        val root = screen()
        val top = LinearLayout(this)
        top.addView(button("\u2190") { home() }, lp(-2, -2))
        top.addView(label("AI", 22f), lp(0, -2, 1f))
        top.addView(button("Clear") {
            confirm("Clear chat history?") {
                chatFile.delete()
                chat()
            }
        }, lp(-2, -2))
        root.addView(top)
        val list = column()
        history().forEach { bubble(list, it.getString("r"), it.getString("t")) }
        if (busy) live = bubble(list, "model", liveText.ifEmpty { "..." })
        scroll = ScrollView(this).apply { addView(list) }
        root.addView(scroll, lp(-1, 0, 1f))
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            hint = "Message"
            maxLines = 5
            setText(draft)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
        }
        val row = LinearLayout(this)
        row.addView(button(if (attach == null) "+" else "\u2713") {
            draft = input.text.toString()
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 3)
        }, lp(-2, -2))
        row.addView(input, lp(0, -2, 1f))
        row.addView(button("Send", "#5B6CFF") { send(input.text.toString().trim()) }, lp(-2, -2))
        root.addView(row)
        setContentView(root)
        bottom()
    }

    private fun send(message: String) {
        if (busy || (message.isEmpty() && attach == null)) return
        val key = store.apiKey()
        if (key.isEmpty()) return keySettings()
        val file = attach
        remember("user", if (file == null) message else "$message\n[file: $attachName]")
        val past = history().takeLast(20)
        val contents = JSONArray()
        past.forEachIndexed { i, m ->
            val parts = JSONArray().put(JSONObject().put("text", m.getString("t")))
            if (i == past.lastIndex && file != null) parts.put(file)
            contents.put(JSONObject().put("role", m.getString("r")).put("parts", parts))
        }
        val mine = store.listWidgets().take(8).joinToString("\n") {
            "id=${it.id} name=${it.name} html=${it.htmlOverride.take(1500)}"
        }
        val system = "You are the widcat assistant. Use the widget tool to create, update, delete a widget " +
            "or put it on the home screen (action home). For create and update send a complete self-contained " +
            "HTML document designed for a 260x150 CSS px card, rounded, no external resources. Draw real " +
            "graphics with inline SVG or CSS. Home screen widgets are still snapshots, so the first frame " +
            "must look complete. For a spinning sun, do not draw the sun: put <!--spin-sun--> in the HTML and keep the top-right corner empty. Current widgets:\n$mine"
        val tool = """{"functionDeclarations":[{"name":"widget","description":"Manage the user's widgets","parameters":{"type":"OBJECT","properties":{"action":{"type":"STRING","enum":["create","update","delete","home"]},"id":{"type":"STRING"},"name":{"type":"STRING"},"html":{"type":"STRING"}},"required":["action","id"]}}]}"""
        val body = JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
            .put("contents", contents)
            .put("tools", JSONArray().put(JSONObject(tool))).toString()
        draft = ""
        attach = null
        busy = true
        liveText = ""
        chat()
        stream(key, body)
        animate()
    }

    private fun animate() {
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        var shown = 0
        var tick = 0
        handler.post(object : Runnable {
            override fun run() {
                if (!busy || isDestroyed) return
                tick++
                val full = liveText
                if (shown > full.length) shown = 0
                val before = shown
                shown = minOf(full.length, shown + maxOf(2, (full.length - shown) / 12))
                live?.text = if (full.isEmpty()) "Thinking" + ".".repeat(tick / 10 % 3 + 1)
                    else full.take(shown) + " \u258D"
                if (shown != before) bottom()
                handler.postDelayed(this, 30)
            }
        })
    }

    private fun stream(key: String, body: String) {
        Thread {
            val reply = StringBuilder()
            val calls = mutableListOf<JSONObject>()
            var attempt = 1
            var result: Result<Unit>
            while (true) {
                reply.setLength(0)
                calls.clear()
                runOnUiThread { liveText = "" }
                result = runCatching {
                val conn = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:streamGenerateContent?alt=sse")
                    .openConnection() as HttpURLConnection
                conn.requestMethod = "POST"
                conn.doOutput = true
                conn.connectTimeout = 15000
                conn.readTimeout = 60000
                conn.setRequestProperty("Content-Type", "application/json")
                conn.setRequestProperty("x-goog-api-key", key)
                conn.outputStream.use { it.write(body.toByteArray()) }
                if (conn.responseCode !in 200..299) {
                    error("HTTP ${conn.responseCode} ${conn.errorStream?.bufferedReader()?.readText()?.take(200)}")
                }
                conn.inputStream.bufferedReader().forEachLine { line ->
                    if (!line.startsWith("data:")) return@forEachLine
                    val parts = JSONObject(line.substring(5)).optJSONArray("candidates")?.optJSONObject(0)
                        ?.optJSONObject("content")?.optJSONArray("parts") ?: return@forEachLine
                    for (i in 0 until parts.length()) {
                        val part = parts.getJSONObject(i)
                        part.optJSONObject("functionCall")?.optJSONObject("args")?.let { calls.add(it) }
                        val piece = part.optString("text")
                        if (piece.isNotEmpty() && !part.optBoolean("thought")) {
                            reply.append(piece)
                            val soFar = reply.toString()
                            runOnUiThread { liveText = soFar }
                        }
                    }
                }
                }
                val error = result.exceptionOrNull()
                val why = error?.message.orEmpty()
                val temporary = error is java.io.IOException || why.startsWith("HTTP 5") || why.startsWith("HTTP 429")
                if (!temporary || attempt == 4) break
                attempt++
                Thread.sleep(3000)
            }
            if (result.isSuccess && reply.isNotEmpty()) Thread.sleep(900)
            runOnUiThread {
                busy = false
                result.onFailure { reply.append("\nError: ${it.message.orEmpty().replace(key, "***")}") }
                if (reply.isNotEmpty()) remember("model", reply.toString().trim())
                if (onChat) chat()
                if (result.isSuccess && calls.isNotEmpty() && !isDestroyed) permission(calls)
            }
        }.start()
    }

    private fun permission(calls: List<JSONObject>) {
        val known = store.listWidgets().map { it.id }
        val cfg = getSharedPreferences("widget_cfg", MODE_PRIVATE)
        if (calls.all { it.optString("action") == "update" && it.optString("id") in known &&
                !cfg.getBoolean("confirm_" + it.optString("id"), true) }) {
            calls.forEach { run(it) }
            refresh()
            if (onChat) chat() else if (onHome) home()
            return
        }
        val summary = calls.joinToString("\n") { "\u2022 ${it.optString("action")}: ${it.optString("name", it.optString("id"))}" }
        AlertDialog.Builder(this)
            .setTitle("Allow the AI to create, update, delete your widget?")
            .setMessage(summary).setCancelable(false)
            .setPositiveButton("Allow") { _, _ ->
                calls.forEach { run(it) }
                refresh()
                remember("model", "Done:\n$summary")
                if (onChat) chat() else if (onHome) home() else phone()
            }
            .setNegativeButton("Deny") { _, _ ->
                remember("model", "Widget change denied")
                if (onChat) chat()
            }.show()
    }

    private fun run(call: JSONObject) {
        val id = call.optString("id").replace(Regex("[^A-Za-z0-9_-]"), "_").take(40)
        if (id.isEmpty()) return
        val old = store.listWidgets().find { it.id == id }
        when (call.optString("action")) {
            "create", "update" -> {
                val html = call.optString("html")
                val name = call.optString("name", old?.name ?: "Widget")
                if (html.isNotBlank()) store.upsertWidget(
                    (old ?: WidgetRecord(id = id, name = name)).copy(name = name, htmlOverride = html))
            }
            "delete" -> store.deleteWidget(id)
            "home" -> if (old != null) addHome(id)
        }
    }

    private fun keySettings() {
        val input = EditText(this).apply {
            hint = "Paste new Gemini key"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        var dialog: AlertDialog? = null
        val body = column()
        body.addView(label(if (store.apiKey().isEmpty()) "Missing" else "Configured"))
        body.addView(input)
        fun item(name: String, action: () -> Unit) = body.addView(button(name) {
            dialog?.dismiss()
            action()
        }, lp(-1, -2))
        item("Save / Rotate Key") {
            if (input.text.isNotBlank()) store.saveApiKey(input.text.toString())
        }
        item("Clear Key") {
            store.saveApiKey("")
            contentResolver.persistedUriPermissions.forEach {
                contentResolver.releasePersistableUriPermission(it.uri, 3)
            }
        }
        item("Export to folder (plain text)") { startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), 1) }
        item("Import from folder") { startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), 2) }
        dialog = AlertDialog.Builder(this).setTitle("API key").setView(body)
            .setNegativeButton("Close", null).show()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data ?: return
        if (resultCode != RESULT_OK) return
        runCatching {
            if (requestCode == 3) {
                readFile(uri)
                chat()
            } else {
                contentResolver.takePersistableUriPermission(uri, 3)
                if (requestCode == 1) backup(uri) else check(restore(uri))
                toast("Done")
            }
        }.onFailure { toast("Failed: file missing, too large or unreadable") }
    }

    private fun readFile(uri: Uri) {
        val type = contentResolver.getType(uri) ?: "text/plain"
        val bytes = contentResolver.openInputStream(uri)!!.use { stream ->
            check(stream.available() <= 4000000)
            stream.readBytes()
        }
        check(bytes.size <= 4000000)
        attach = if (type.startsWith("image/") || type == "application/pdf") {
            JSONObject().put("inlineData", JSONObject().put("mimeType", type)
                .put("data", Base64.encodeToString(bytes, Base64.NO_WRAP)))
        } else {
            JSONObject().put("text", "Attached file:\n" + String(bytes).take(20000))
        }
        attachName = uri.lastPathSegment?.substringAfterLast('/') ?: "file"
    }

    private fun keyFile(tree: Uri): Uri? {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        contentResolver.query(children, arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME), null, null, null)?.use {
            while (it.moveToNext()) {
                if (it.getString(1) == "gemini.key") return DocumentsContract.buildDocumentUriUsingTree(tree, it.getString(0))
            }
        }
        return null
    }

    private fun backup(tree: Uri) {
        val key = store.apiKey()
        check(key.isNotEmpty())
        val folder = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val file = keyFile(tree)
            ?: DocumentsContract.createDocument(contentResolver, folder, "application/octet-stream", "gemini.key")!!
        contentResolver.openOutputStream(file, "wt")!!.use { it.write(key.toByteArray()) }
    }

    private fun restore(tree: Uri): Boolean = runCatching {
        val key = contentResolver.openInputStream(keyFile(tree)!!)!!.bufferedReader().use { it.readText().trim() }
        check(key.isNotEmpty())
        store.saveApiKey(key)
    }.isSuccess
}
