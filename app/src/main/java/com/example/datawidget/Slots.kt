package com.example.datawidget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.example.datawidget.studio.WidgetStorage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Slots {
    private fun component(c: Context, n: Int) = ComponentName(c.packageName,
        "com.example.datawidget." + if (n == 1) "DataWidgetProvider" else "Slot$n")

    fun created(c: Context, id: String): Long {
        val prefs = c.getSharedPreferences("widget_times", Context.MODE_PRIVATE)
        var time = prefs.getLong(id, 0)
        if (time == 0L) {
            time = id.toLongOrNull()?.takeIf { it > 1_000_000_000_000L } ?: System.currentTimeMillis()
            prefs.edit().putLong(id, time).apply()
        }
        return time
    }

    fun date(c: Context, id: String): String =
        SimpleDateFormat("d MMM yyyy, h:mm a", Locale.getDefault()).format(Date(created(c, id)))

    fun newest(c: Context) = WidgetStorage(c).listWidgets().sortedByDescending { created(c, it.id) }

    fun number(manager: AppWidgetManager, id: Int): Int =
        manager.getAppWidgetInfo(id)?.provider?.className?.substringAfterLast("Slot", "")?.toIntOrNull() ?: 1

    fun ids(c: Context): IntArray {
        val manager = AppWidgetManager.getInstance(c)
        return (1..10).flatMap { manager.getAppWidgetIds(component(c, it)).toList() }.toIntArray()
    }

    fun sync(c: Context) {
        val count = newest(c).size
        val manager = AppWidgetManager.getInstance(c)
        for (n in 2..10) {
            val part = component(c, n)
            val on = n <= count || manager.getAppWidgetIds(part).isNotEmpty()
            c.packageManager.setComponentEnabledSetting(part,
                if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP)
        }
    }
}

class Slot2 : DataWidgetProvider()
class Slot3 : DataWidgetProvider()
class Slot4 : DataWidgetProvider()
class Slot5 : DataWidgetProvider()
class Slot6 : DataWidgetProvider()
class Slot7 : DataWidgetProvider()
class Slot8 : DataWidgetProvider()
class Slot9 : DataWidgetProvider()
class Slot10 : DataWidgetProvider()
