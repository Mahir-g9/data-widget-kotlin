package com.example.datawidget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("widget_prefs", MODE_PRIVATE)
        val defaultHtml = assets.open("data_widget.html").bufferedReader().use { it.readText() }
        val mgr = AppWidgetManager.getInstance(this)
        val widget = ComponentName(this, DataWidgetProvider::class.java)
        val editor = EditText(this).apply {
            setText(prefs.getString("html", defaultHtml))
            minLines = 12
        }
        fun save() {
            prefs.edit().putString("html", editor.text.toString()).apply()
        }
        val saveBtn = Button(this).apply {
            text = "Save & Refresh Widget"
            setOnClickListener {
                save()
                sendBroadcast(Intent(this@MainActivity, DataWidgetProvider::class.java).apply {
                    action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, mgr.getAppWidgetIds(widget))
                })
            }
        }
        val addBtn = Button(this).apply {
            text = "Add Widget to Home Screen"
            setOnClickListener {
                save()
                val asked = Build.VERSION.SDK_INT >= 26 &&
                    mgr.isRequestPinAppWidgetSupported &&
                    mgr.requestPinAppWidget(widget, null, null)
                if (!asked) {
                    Toast.makeText(this@MainActivity, "Long-press home screen > Widgets > widcat", Toast.LENGTH_LONG).show()
                }
            }
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 32, 32, 32)
            addView(saveBtn)
            addView(addBtn)
            addView(editor)
        })
        Toast.makeText(this, "widcat Studio v2.0.0", Toast.LENGTH_SHORT).show()
    }
}
