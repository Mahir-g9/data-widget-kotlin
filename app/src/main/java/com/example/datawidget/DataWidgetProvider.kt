package com.example.datawidget

import android.app.Activity
import android.app.AlertDialog
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.webkit.WebView
import android.widget.RemoteViews
import com.example.datawidget.studio.WidgetHtmlCompiler
import com.example.datawidget.studio.WidgetStorage

open class DataWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        if (appWidgetIds.isEmpty()) return
        val app = context.applicationContext
        val prefs = app.getSharedPreferences("widget_prefs", Context.MODE_PRIVATE)
        val saved = runCatching { WidgetStorage(app).listWidgets() }.getOrDefault(emptyList())
        val pages = appWidgetIds.map { id ->
            var design = prefs.getString("w_$id", null)
            if (design == null) {
                design = prefs.getString("pending", null)
                if (design != null) prefs.edit().putString("w_$id", design).remove("pending").apply()
            }
            if (design == null) {
                design = Slots.newest(app).getOrNull(Slots.number(manager, id) - 1)?.id
                if (design != null) prefs.edit().putString("w_$id", design).apply()
            }
            val html = saved.find { it.id == design }?.let { WidgetHtmlCompiler.compile(it) }
                ?: "<body style='background:#14161c;color:white;font:18px sans-serif;text-align:center;padding-top:60px'>Tap to choose a widget</body>"
            id to WebView(app).apply {
                settings.javaScriptEnabled = true
                settings.blockNetworkLoads = true
                setBackgroundColor(0)
                setLayerType(View.LAYER_TYPE_SOFTWARE, null)
                measure(View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(420, View.MeasureSpec.EXACTLY))
                layout(0, 0, 720, 420)
                loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
            }
        }
        val all = Slots.ids(app)
        val seconds = all.toList().mapNotNull { id ->
            saved.find { it.id == prefs.getString("w_$id", null) }?.settings?.custom
        }.minOfOrNull { it.days * 86400L + it.hours * 3600L + it.minutes * 60L + it.seconds }
        if (seconds != null && seconds > 0) {
            val again = Intent(app, DataWidgetProvider::class.java)
                .setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, all)
            val alarm = app.getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager
            alarm.set(android.app.AlarmManager.ELAPSED_REALTIME,
                android.os.SystemClock.elapsedRealtime() + seconds.coerceAtLeast(60L) * 1000,
                PendingIntent.getBroadcast(app, 1, again,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
        }
        val pending = goAsync()
        Handler(Looper.getMainLooper()).postDelayed({
            try {
                for ((id, web) in pages) {
                    val bmp = Bitmap.createBitmap(720, 420, Bitmap.Config.ARGB_8888)
                    web.draw(Canvas(bmp))
                    val pick = Intent(app, PickActivity::class.java)
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    val views = RemoteViews(app.packageName, R.layout.widget_data)
                    views.setImageViewBitmap(R.id.widget_image, bmp)
                    val shown = saved.find { it.id == prefs.getString("w_$id", null) }
                    views.setViewVisibility(R.id.sun,
                        if (shown?.htmlOverride?.contains("spin-sun") == true) View.VISIBLE else View.GONE)
                    views.setOnClickPendingIntent(R.id.widget_image, PendingIntent.getActivity(app, id, pick,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
                    manager.updateAppWidget(id, views)
                    web.destroy()
                }
            } finally {
                pending.finish()
            }
        }, 900)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val edit = context.getSharedPreferences("widget_prefs", Context.MODE_PRIVATE).edit()
        appWidgetIds.forEach { edit.remove("w_$it") }
        edit.apply()
    }
}

class PickActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0)
        val list = Slots.newest(this)
        if (list.isEmpty()) {
            startActivity(Intent(this, MainActivity::class.java))
            finish()
            return
        }
        AlertDialog.Builder(this).setTitle("Choose a design")
            .setItems(list.map { it.name + "\n" + Slots.date(this, it.id) }.toTypedArray()) { _, i ->
                getSharedPreferences("widget_prefs", MODE_PRIVATE).edit().putString("w_$id", list[i].id).apply()
                sendBroadcast(Intent(this, DataWidgetProvider::class.java)
                    .setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, intArrayOf(id)))
                finish()
            }
            .setOnCancelListener { finish() }.show()
    }
}
