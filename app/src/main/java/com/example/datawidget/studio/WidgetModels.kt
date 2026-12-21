package com.example.datawidget.studio

data class CustomInterval(val seconds: Int = 0, val minutes: Int = 30, val hours: Int = 0, val days: Int = 0)
data class WidgetSettings(
    val keepUpdating: Boolean = false,
    val intervalMode: String = "minute",
    val custom: CustomInterval = CustomInterval(),
    val resizableAfterAdd: Boolean = true,
    val allowInternet: Boolean = false,
    val rememberSettings: Boolean = true,
    val spanCols: Int = 4,
    val spanRows: Int = 2
)
data class WidgetRecord(
    val id: String,
    val name: String,
    val version: String = "1.0.1",
    val kind: String = "tracker",
    val theme: String = "dark",
    val headline: String = "0.00000",
    val unit: String = "GB",
    val subtext: String = "",
    val primaryColor: String = "#ffe53b",
    val secondaryColor: String = "#ffb800",
    val textColor: String = "#2a2000",
    val radiusDp: Int = 34,
    val htmlOverride: String = "",
    val settings: WidgetSettings = WidgetSettings()
)
