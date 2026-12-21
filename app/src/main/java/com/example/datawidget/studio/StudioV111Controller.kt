package com.example.datawidget.studio

import android.content.Context

object StudioV111Controller {
    const val VERSION_NAME = "2.1.0"

    data class DraftState(
        val activeTab: String = "create", // "home" | "create"
        val allowAiCreate: Boolean = false,
        val sandboxOpen: Boolean = false,
        val chatHistory: MutableList<String> = mutableListOf(),
        val draftJson: String = """{"version":"2.1.0","kind":"tracker","theme":"dark","headline":"10.00000","unit":"GB"}"""
    )

    fun loadRegistry(ctx: Context): List<WidgetRecord> = WidgetStorage(ctx).listWidgets()
}
