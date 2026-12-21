package com.example.datawidget.studio

object WidgetHtmlCompiler {
    fun compile(w: WidgetRecord): String {
        if (w.htmlOverride.isNotBlank()) return w.htmlOverride
        val bg = if (w.theme == "light") "#eceef3" else "#07080c"
        val fg = if (w.theme == "light") "#14161c" else "#f4f5f8"
        return """<!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><style>
html,body{margin:0;padding:8px;background:$bg;color:$fg;font-family:system-ui,-apple-system,sans-serif}
.card{border-radius:${w.radiusDp}px;padding:22px;background:linear-gradient(145deg,${w.primaryColor},${w.secondaryColor});color:${w.textColor};overflow:hidden}
.num{font-size:44px;font-weight:700;font-variant-numeric:tabular-nums;line-height:1.05}
.sub{margin-top:6px;font-size:16px;opacity:.85}
</style></head><body><div class="card"><div class="num">${w.headline} <span style="font-size:20px">${w.unit}</span></div><div class="sub">${w.subtext}</div></div></body></html>"""
    }
}
