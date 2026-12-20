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
        val prefs = context.getSharedPreferences("widget_prefs", Context.MODE_PRIVATE)
        val fallback = context.assets.open("data_widget.html").bufferedReader().use { it.readText() }
        val html = prefs.getString("html", fallback) ?: fallback

        for (id in appWidgetIds) {
            renderHtmlToWidget(context, manager, id, html)
        }
    }

    private fun renderHtmlToWidget(context: Context, manager: AppWidgetManager, widgetId: Int, html: String) {
        val widthPx = 720
        val heightPx = 420
        val webView = WebView(context).apply {
            settings.javaScriptEnabled = true
            layout(0, 0, widthPx, heightPx)
            measure(
                View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY)
            )
            loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
        }
        Handler(Looper.getMainLooper()).postDelayed({
            val bmp = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            webView.draw(canvas)

            val views = RemoteViews(context.packageName, R.layout.widget_data).apply {
                setImageViewBitmap(R.id.widget_image, bmp)
                val refreshIntent = Intent(context, DataWidgetProvider::class.java).apply {
                    action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, intArrayOf(widgetId))
                }
                val pi = PendingIntent.getBroadcast(
                    context, widgetId, refreshIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                setOnClickPendingIntent(R.id.widget_image, pi)
            }
            manager.updateAppWidget(widgetId, views)
            webView.destroy()
        }, 1200)
    }
}
