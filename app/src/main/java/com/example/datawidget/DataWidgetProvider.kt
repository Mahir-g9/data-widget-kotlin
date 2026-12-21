package com.example.datawidget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.view.View
import android.webkit.WebView
import android.widget.RemoteViews

class DataWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        if (appWidgetIds.isEmpty()) return
        val app = context.applicationContext
        val prefs = app.getSharedPreferences("widget_prefs", Context.MODE_PRIVATE)
        val fallback = app.assets.open("data_widget.html").bufferedReader().use { it.readText() }
        val html = prefs.getString("html", fallback) ?: fallback
        val width = 720
        val height = 420
        val pages = appWidgetIds.map { id ->
            id to WebView(app).apply {
                settings.javaScriptEnabled = true
                setLayerType(View.LAYER_TYPE_SOFTWARE, null)
                measure(
                    View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
                )
                layout(0, 0, width, height)
                loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
            }
        }
        val pending = goAsync()
        Handler(Looper.getMainLooper()).postDelayed({
            try {
                for ((id, web) in pages) {
                    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    web.draw(Canvas(bmp))
                    val refresh = Intent(app, DataWidgetProvider::class.java).apply {
                        action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                        putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, intArrayOf(id))
                    }
                    val pi = PendingIntent.getBroadcast(
                        app, id, refresh,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    val views = RemoteViews(app.packageName, R.layout.widget_data)
                    views.setImageViewBitmap(R.id.widget_image, bmp)
                    views.setOnClickPendingIntent(R.id.widget_image, pi)
                    manager.updateAppWidget(id, views)
                    web.destroy()
                }
            } finally {
                pending.finish()
            }
        }, 1200)
    }
}
