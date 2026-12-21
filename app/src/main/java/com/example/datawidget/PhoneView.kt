package com.example.datawidget

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.Toast
import com.example.datawidget.studio.WidgetHtmlCompiler
import com.example.datawidget.studio.WidgetRecord
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

class PhoneView(private val activity: Activity, private val designs: Map<String, WidgetRecord>) : FrameLayout(activity) {
    private class Item(val id: String, var x: Int, var y: Int, var w: Int, var h: Int)

    private val prefs = activity.getSharedPreferences("phone_preview", 0)
    private val items = mutableListOf<Item>()
    private var resizing: Item? = null
    private val cellW get() = width / 4f
    private val cellH get() = height / 6f

    init {
        background = GradientDrawable().apply {
            setColor(Color.parseColor("#1B2440"))
            cornerRadius = 70f
            setStroke(10, Color.DKGRAY)
        }
        val saved = JSONArray(prefs.getString("items", "[]"))
        for (i in 0 until saved.length()) {
            val o = saved.getJSONObject(i)
            if (designs.containsKey(o.getString("id"))) {
                items.add(Item(o.getString("id"), o.getInt("x"), o.getInt("y"), o.getInt("w"), o.getInt("h")))
            }
        }
        setOnClickListener {
            if (resizing != null) {
                resizing = null
                draw()
            }
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        post { draw() }
    }

    fun placeDraft() {
        items.removeAll { it.id == "draft" }
        add("draft")
    }

    fun add(id: String) {
        for ((w, h) in listOf((designs[id]?.settings?.spanCols ?: 4) to (designs[id]?.settings?.spanRows ?: 2), 4 to 2, 2 to 2, 2 to 1, 1 to 1)) {
            for (y in 0..6 - h) for (x in 0..4 - w) {
                if (free(x, y, w, h, null)) {
                    items.add(Item(id, x, y, w, h))
                    save()
                    draw()
                    return
                }
            }
        }
        Toast.makeText(activity, "Phone is full", Toast.LENGTH_SHORT).show()
    }

    private fun free(x: Int, y: Int, w: Int, h: Int, self: Item?) =
        x >= 0 && y >= 0 && w > 0 && h > 0 && x + w <= 4 && y + h <= 6 &&
            items.none { it !== self && x < it.x + it.w && it.x < x + w && y < it.y + it.h && it.y < y + h }

    private fun save() {
        val all = JSONArray()
        items.forEach {
            all.put(JSONObject().put("id", it.id).put("x", it.x).put("y", it.y).put("w", it.w).put("h", it.h))
        }
        prefs.edit().putString("items", all.toString()).apply()
    }

    private fun place(view: View, l: Int, t: Int, w: Int, h: Int) {
        view.layoutParams = LayoutParams(w, h).apply {
            leftMargin = l
            topMargin = t
        }
    }

    private fun fit(web: View, w: Int, h: Int) {
        val s = min(w / 720f, h / 420f)
        web.pivotX = 0f
        web.pivotY = 0f
        web.scaleX = s
        web.scaleY = s
        web.translationX = (w - 720 * s) / 2
        web.translationY = (h - 420 * s) / 2
    }

    private fun draw() {
        removeAllViews()
        for (item in items) {
            val design = designs[item.id] ?: continue
            val l = (item.x * cellW).toInt()
            val t = (item.y * cellH).toInt()
            val w = (item.w * cellW).toInt()
            val h = (item.h * cellH).toInt()
            val box = FrameLayout(activity)
            val web = WebView(activity).apply {
                settings.javaScriptEnabled = true
                settings.blockNetworkLoads = true
                setBackgroundColor(Color.TRANSPARENT)
                loadDataWithBaseURL(null, WidgetHtmlCompiler.compile(design), "text/html", "utf-8", null)
            }
            box.addView(web, LayoutParams(720, 420))
            fit(web, w, h)
            val cover = View(activity)
            hold(cover, item)
            box.addView(cover, LayoutParams(-1, -1))
            place(box, l, t, w, h)
            addView(box)
            if (item === resizing) {
                box.foreground = GradientDrawable().apply { setStroke(5, Color.WHITE) }
            }
        }
        resizing?.let { item -> handles(item) }
    }

    private fun hold(cover: View, item: Item) {
        val handler = Handler(Looper.getMainLooper())
        val menu = Runnable {
            AlertDialog.Builder(activity).setItems(arrayOf("Resize", "Remove widget")) { _, choice ->
                if (choice == 0) resizing = item else {
                    items.remove(item)
                    resizing = null
                    save()
                }
                draw()
            }.show()
        }
        var startX = 0f
        var startY = 0f
        val slop = ViewConfiguration.get(activity).scaledTouchSlop
        cover.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = e.x
                    startY = e.y
                    handler.postDelayed(menu, 500)
                }
                MotionEvent.ACTION_MOVE ->
                    if (abs(e.x - startX) > slop || abs(e.y - startY) > slop) handler.removeCallbacks(menu)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> handler.removeCallbacks(menu)
            }
            true
        }
    }

    private fun handles(item: Item) {
        val box = getChildAt(items.indexOf(item)) as FrameLayout
        val size = (32 * resources.displayMetrics.density).toInt()
        for (edge in 0..3) {
            val l = item.x * cellW
            val t = item.y * cellH
            val r = l + item.w * cellW
            val b = t + item.h * cellH
            val handle = View(activity)
            handle.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.WHITE)
                setStroke(6, Color.parseColor("#5B6CFF"))
            }
            val cx = when (edge) { 0 -> l; 2 -> r; else -> (l + r) / 2 }
            val cy = when (edge) { 1 -> t; 3 -> b; else -> (t + b) / 2 }
            place(handle, (cx.toInt() - size / 2).coerceIn(0, width - size),
                (cy.toInt() - size / 2).coerceIn(0, height - size), size, size)
            var startX = 0f
            var startY = 0f
            var nl = l
            var nt = t
            var nr = r
            var nb = b
            handle.setOnTouchListener { v, e ->
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = e.rawX
                        startY = e.rawY
                        parent.requestDisallowInterceptTouchEvent(true)
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = e.rawX - startX
                        val dy = e.rawY - startY
                        when (edge) {
                            0 -> nl = (l + dx).coerceIn(0f, r - cellW)
                            1 -> nt = (t + dy).coerceIn(0f, b - cellH)
                            2 -> nr = (r + dx).coerceIn(l + cellW, width.toFloat())
                            else -> nb = (b + dy).coerceIn(t + cellH, height.toFloat())
                        }
                        place(box, nl.toInt(), nt.toInt(), (nr - nl).toInt(), (nb - nt).toInt())
                        fit(box.getChildAt(0), (nr - nl).toInt(), (nb - nt).toInt())
                        v.translationX = if (edge == 0 || edge == 2) dx else 0f
                        v.translationY = if (edge == 1 || edge == 3) dy else 0f
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        val x = (nl / cellW).roundToInt()
                        val y = (nt / cellH).roundToInt()
                        val w = (nr / cellW).roundToInt() - x
                        val h = (nb / cellH).roundToInt() - y
                        if (free(x, y, w, h, item)) {
                            item.x = x
                            item.y = y
                            item.w = w
                            item.h = h
                            save()
                        }
                        post { draw() }
                    }
                }
                true
            }
            addView(handle)
        }
    }
}
