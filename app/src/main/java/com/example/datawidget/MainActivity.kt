package com.example.datawidget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("widget_prefs", MODE_PRIVATE)
        val defaultHtml = assets.open("data_widget.html").bufferedReader().use { it.readText() }

        val editor = EditText(this).apply {
            setText(prefs.getString("html", defaultHtml))
            minLines = 12
        }
        val saveBtn = Button(this).apply {
            text = "Save & Refresh Widget"
            setOnClickListener {
                prefs.edit().putString("html", editor.text.toString()).apply()
                val mgr = AppWidgetManager.getInstance(this@MainActivity)
                val ids = mgr.getAppWidgetIds(ComponentName(this@MainActivity, DataWidgetProvider::class.java))
                val intent = Intent(this@MainActivity, DataWidgetProvider::class.java).apply {
                    action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                }
                sendBroadcast(intent)
            }
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 32, 32, 32)
            addView(saveBtn)
            addView(editor)
        }
        setContentView(root)
        android.widget.Toast.makeText(this, "widcat Studio v1.1.1", android.widget.Toast.LENGTH_SHORT).show()
    }
}
