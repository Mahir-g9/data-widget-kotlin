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
import android.view.Gravity
import android.view.View
import android.webkit.WebView
import android.widget.*
import androidx.core.widget.doAfterTextChanged
import com.example.datawidget.studio.*
import org.json.JSONObject

class MainActivity : Activity() {
    private val store by lazy { WidgetStorage(this) }
    private lateinit var content: FrameLayout
    private var tab = 0
    private var draft = ""
    private var prompt = ""
    private var busy = false
    private var editing: WidgetRecord? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val fallback = assets.open("data_widget.html").bufferedReader().use { it.readText() }
        draft = getSharedPreferences("widget_prefs", MODE_PRIVATE).getString("html", fallback) ?: fallback
        content = FrameLayout(this)
        val nav = row(button("Home") { show(0) }, button("Create") { show(1) }, button("Preview") { show(2) })
        val root = column(nav, content)
        root.setBackgroundColor(Color.parseColor("#07080C"))
        root.setPadding(24, 24, 24, 24)
        setContentView(root)
        if (store.apiKey().isEmpty()) contentResolver.persistedUriPermissions.firstOrNull()?.let { restore(it.uri) }
        show(0)
    }

    private fun button(label: String, action: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        setOnClickListener { action() }
    }
    private fun column(vararg views: View) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        views.forEach { addView(it) }
    }
    private fun row(vararg views: View) = LinearLayout(this).apply {
        views.forEach { addView(it, LinearLayout.LayoutParams(0, -2, 1f)) }
    }
    private fun label(value: String) = TextView(this).apply {
        text = value
        textSize = 16f
        setTextColor(Color.WHITE)
        setPadding(8, 16, 8, 16)
    }
    private fun field(value: String, hintText: String, lines: Int) = EditText(this).apply {
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        setText(value)
        hint = hintText
        minLines = lines
        gravity = Gravity.TOP
        setTextColor(Color.WHITE)
        setHintTextColor(Color.GRAY)
    }
    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    private fun confirm(message: String, yes: () -> Unit) {
        AlertDialog.Builder(this).setMessage(message)
            .setPositiveButton("Yes") { _, _ -> yes() }
            .setNegativeButton("No", null).show()
    }

    private fun show(index: Int) {
        tab = index
        content.removeAllViews()
        val page = when (index) {
            0 -> home()
            1 -> create()
            else -> preview()
        }
        content.addView(ScrollView(this).apply { addView(page) })
    }

    private fun home(): View {
        val status = if (store.apiKey().isEmpty()) "Missing" else "Configured"
        val page = column(
            label("API key: $status"),
            button("API key settings") { keySettings() },
            button("New widget") {
                editing = null
                draft = ""
                prompt = ""
                show(1)
            }
        )
        val widgets = runCatching { store.listWidgets() }.getOrDefault(emptyList())
        if (widgets.isEmpty()) page.addView(label("No saved widgets yet"))
        for (w in widgets) {
            val item = LinearLayout(this)
            item.addView(button(w.name) { load(w); show(2) }, LinearLayout.LayoutParams(0, -2, 1f))
            val more = button("\u22EE") {}
            more.setOnClickListener {
                PopupMenu(this, more).apply {
                    listOf("Edit Code", "Edit Settings", "Delete").forEach { menu.add(it) }
                    setOnMenuItemClickListener { choice ->
                        when (choice.title.toString()) {
                            "Edit Code" -> { load(w); show(1) }
                            "Edit Settings" -> widgetSettings(w)
                            else -> confirm("Delete ${w.name}?") {
                                store.deleteWidget(w.id)
                                if (editing?.id == w.id) editing = null
                                show(0)
                            }
                        }
                        true
                    }
                    show()
                }
            }
            item.addView(more)
            page.addView(item)
        }
        return page
    }

    private fun load(w: WidgetRecord) {
        editing = w
        draft = w.htmlOverride.ifBlank {
            JSONObject().put("name", w.name).put("theme", w.theme).put("headline", w.headline)
                .put("unit", w.unit).put("subtext", w.subtext).put("primaryColor", w.primaryColor)
                .put("secondaryColor", w.secondaryColor).put("textColor", w.textColor)
                .put("radiusDp", w.radiusDp).toString(2)
        }
    }

    private fun widgetSettings(w: WidgetRecord) {
        val name = field(w.name, "Name", 1)
        val radius = field(w.radiusDp.toString(), "Corner radius 0-60", 1)
        val light = CheckBox(this).apply {
            text = "Light theme"
            isChecked = w.theme == "light"
        }
        AlertDialog.Builder(this).setTitle("Widget settings")
            .setView(column(name, radius, light))
            .setPositiveButton("Save") { _, _ ->
                val updated = w.copy(
                    name = name.text.toString().ifBlank { w.name },
                    radiusDp = (radius.text.toString().toIntOrNull() ?: w.radiusDp).coerceIn(0, 60),
                    theme = if (light.isChecked) "light" else "dark"
                )
                store.upsertWidget(updated)
                if (editing?.id == w.id) load(updated)
                show(0)
            }
            .setNegativeButton("Cancel", null).show()
    }

    private fun record(): WidgetRecord? {
        val source = draft.trim()
        val base = editing ?: WidgetRecord(id = System.currentTimeMillis().toString(), name = "Widget")
        if (source.startsWith("<")) return base.copy(htmlOverride = source)
        return runCatching {
            val o = JSONObject(source)
            fun text(key: String, old: String) = o.optString(key, old).replace("<", "").replace(">", "")
            fun color(key: String, old: String) =
                o.optString(key, old).takeIf { it.matches(Regex("#[0-9a-fA-F]{3,8}")) } ?: old
            base.copy(
                name = text("name", base.name), theme = text("theme", base.theme),
                headline = text("headline", base.headline), unit = text("unit", base.unit),
                subtext = text("subtext", base.subtext),
                primaryColor = color("primaryColor", base.primaryColor),
                secondaryColor = color("secondaryColor", base.secondaryColor),
                textColor = color("textColor", base.textColor),
                radiusDp = o.optInt("radiusDp", base.radiusDp).coerceIn(0, 60),
                htmlOverride = ""
            )
        }.getOrNull()
    }

    private fun create(): View {
        val ask = field(prompt, "Describe your widget", 3)
        ask.doAfterTextChanged { prompt = it.toString() }
        val code = field(draft, "JSON spec or HTML", 10)
        code.doAfterTextChanged { draft = it.toString() }
        val send = button(if (busy) "Generating..." else "Send") { generate() }
        send.isEnabled = !busy
        return column(
            ask, send, code,
            row(button("Save") { save() }, button("Preview") { show(2) }),
            button("Add / refresh on Home Screen") { apply() }
        )
    }

    private fun generate() {
        val key = store.apiKey()
        if (key.isEmpty()) return keySettings()
        if (prompt.isBlank()) return toast("Write a prompt first")
        val request = if (draft.trim().startsWith("{")) "$prompt\nCurrent spec: $draft" else prompt
        val notes = store.memoryNotes()
        busy = true
        show(1)
        Thread {
            val result = GeminiJsonClient.generateWidgetJson(key, request, notes)
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                busy = false
                if (tab == 1) show(1)
                result.onSuccess { json ->
                    confirm("Use this generated widget?\n\n$json") {
                        draft = json
                        show(2)
                    }
                }.onFailure { toast("Generation failed: ${it.message.orEmpty().replace(key, "***").take(200)}") }
            }
        }.start()
    }

    private fun save() {
        val w = record() ?: return toast("Invalid JSON")
        confirm("Save ${w.name}?") {
            store.upsertWidget(w)
            editing = w
            toast("Saved")
        }
    }

    private fun apply() {
        val w = record() ?: return toast("Invalid JSON")
        confirm("Put this on the home screen? All widcat widgets will show it.") {
            getSharedPreferences("widget_prefs", MODE_PRIVATE).edit()
                .putString("html", WidgetHtmlCompiler.compile(w)).apply()
            val manager = AppWidgetManager.getInstance(this)
            val provider = ComponentName(this, DataWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(provider)
            if (ids.isNotEmpty()) {
                sendBroadcast(Intent(this, DataWidgetProvider::class.java)
                    .setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids))
            } else if (!(Build.VERSION.SDK_INT >= 26 && manager.isRequestPinAppWidgetSupported &&
                    manager.requestPinAppWidget(provider, null, null))) {
                toast("Long-press home screen > Widgets > widcat")
            }
        }
    }

    private fun preview(): View {
        val w = record() ?: return label("Invalid JSON. Fix it in Create.")
        val web = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.blockNetworkLoads = true
        }
        fun render() = web.loadDataWithBaseURL(null, WidgetHtmlCompiler.compile(w), "text/html", "utf-8", null)
        fun size(width: Int, height: Int) {
            web.layoutParams = FrameLayout.LayoutParams(width, height, Gravity.CENTER)
        }
        size(720, 420)
        render()
        val phone = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                setColor(Color.BLACK)
                cornerRadius = 80f
                setStroke(8, Color.DKGRAY)
            }
            minimumHeight = 1100
            addView(web)
        }
        return column(
            row(button("Wide") { size(720, 420) }, button("Short") { size(720, 280) }, button("Square") { size(420, 420) }),
            phone,
            button("Reload data") { render() }
        )
    }

    private fun keySettings() {
        val input = EditText(this).apply {
            hint = "Paste new Gemini key"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        var dialog: AlertDialog? = null
        val body = column(
            label(if (store.apiKey().isEmpty()) "Missing" else "Configured"),
            input,
            button("Save / Rotate Key") {
                if (input.text.isBlank()) toast("Key is empty") else {
                    store.saveApiKey(input.text.toString())
                    dialog?.dismiss()
                    show(tab)
                }
            },
            button("Clear Key") {
                confirm("Clear the key? The backup file is not deleted.") {
                    store.saveApiKey("")
                    contentResolver.persistedUriPermissions.forEach {
                        contentResolver.releasePersistableUriPermission(it.uri, 3)
                    }
                    dialog?.dismiss()
                    show(tab)
                }
            },
            button("Export to folder") {
                confirm("The backup is plain text. Apps with access to that folder can read it. Continue?") {
                    dialog?.dismiss()
                    pickFolder(1)
                }
            },
            button("Import from folder") {
                dialog?.dismiss()
                pickFolder(2)
            }
        )
        dialog = AlertDialog.Builder(this).setTitle("API key")
            .setView(ScrollView(this).apply { addView(body) })
            .setNegativeButton("Close", null).show()
    }

    private fun pickFolder(code: Int) = startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), code)

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val tree = data?.data ?: return
        if (resultCode != RESULT_OK) return
        runCatching {
            contentResolver.takePersistableUriPermission(tree, 3)
            if (requestCode == 1) backup(tree) else if (!restore(tree)) error("No key file")
        }.onSuccess { toast("Done") }.onFailure { toast("Folder backup/restore failed") }
        show(tab)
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
