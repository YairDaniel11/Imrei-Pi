package com.siduri.app.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewAssetLoader
import com.siduri.app.data.AppSettings
import com.siduri.app.prayer.Prayer
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** Colors the reader page uses, as CSS strings. */
data class ReaderColors(val bg: Int, val text: Int, val instr: Int, val accent: Int, val dark: Boolean)

fun readerColors(s: AppSettings, dark: Boolean): ReaderColors {
    val base = if (dark) {
        ReaderColors(Color.BLACK, 0xFFE8E6E3.toInt(), 0xFFB3A48A.toInt(), 0xFFE0B050.toInt(), true)
    } else {
        ReaderColors(0xFFFFFDF8.toInt(), 0xFF1B1B1B.toInt(), 0xFF6B5B3E.toInt(), 0xFF8A5A00.toInt(), false)
    }
    return base.copy(
        text = if (s.textColor != 0) s.textColor else base.text,
        instr = if (s.instrColor != 0) s.instrColor else base.instr,
    )
}

private fun Int.css(): String = String.format("#%06X", 0xFFFFFF and this)
private fun Int.cssAlpha(a: Double): String =
    "rgba(${Color.red(this)},${Color.green(this)},${Color.blue(this)},$a)"

fun displayJson(s: AppSettings, c: ReaderColors): JSONObject = JSONObject()
    .put("divineName", s.divineName)
    .put("nikud", s.nikud)
    .put("teamim", s.teamim)
    .put("align", s.align)
    .put("fontSize", s.fontSize)
    .put("lineHeight", s.lineHeight.toDouble())
    .put("fontFamily", s.fontFamily)
    .put("margin", s.margin)
    .put("speed", s.scrollSpeed)
    .put(
        "colors", JSONObject()
            .put("bg", c.bg.css()).put("text", c.text.css()).put("instr", c.instr.css())
            .put("accent", c.accent.css()).put("subtle", c.accent.cssAlpha(0.14)).put("dark", c.dark),
    )

fun openJson(s: AppSettings, c: ReaderColors, prayer: Prayer, date: LocalDate, israel: Boolean, autoscroll: Boolean): JSONObject {
    val o = JSONObject()
        .put("nusach", s.nusach)
        .put("withMinyan", s.withMinyan)
        .put("isInIsrael", israel)
        .put("date", date.toString())
        .put("autoscroll", autoscroll)
        .put("display", displayJson(s, c))
    if (prayer.isService) o.put("service", prayer.engineId) else o.put("extra", prayer.engineId)
    return o
}

data class NavItem(val label: String, val anchor: String)

/** Receives calls from reader.js (on a WebView thread) and forwards them to the main thread. */
class ReaderBridge(private val listener: () -> Listener?) {
    interface Listener {
        fun onReady()
        fun onLoaded(title: String, nav: List<NavItem>)
        fun onError(message: String)
        fun onTapCenter()
        fun onAutoscroll(on: Boolean)
    }

    private val main = Handler(Looper.getMainLooper())

    @JavascriptInterface fun onReady() { main.post { listener()?.onReady() } }

    @JavascriptInterface fun onLoaded(title: String, navJson: String) {
        val nav = runCatching {
            val a = JSONArray(navJson)
            (0 until a.length()).map { a.getJSONObject(it).let { o -> NavItem(o.getString("label"), o.getString("anchor")) } }
        }.getOrDefault(emptyList())
        main.post { listener()?.onLoaded(title, nav) }
    }

    @JavascriptInterface fun onError(message: String) { main.post { listener()?.onError(message) } }
    @JavascriptInterface fun onTapCenter() { main.post { listener()?.onTapCenter() } }
    @JavascriptInterface fun onAutoscroll(on: Boolean) { main.post { listener()?.onAutoscroll(on) } }
}

/**
 * One WebView for the whole app, created at start-up so the engine is already
 * loaded when the user picks a prayer.
 */
class ReaderWeb(context: Context) {
    var listener: ReaderBridge.Listener? = null
    var ready = false
        private set
    private val pending = mutableListOf<String>()

    // onReady from the page flushes anything queued before it loaded, then forwards.
    private val relay = object : ReaderBridge.Listener {
        override fun onReady() { markReady(); listener?.onReady() }
        override fun onLoaded(title: String, nav: List<NavItem>) { listener?.onLoaded(title, nav) }
        override fun onError(message: String) { listener?.onError(message) }
        override fun onTapCenter() { listener?.onTapCenter() }
        override fun onAutoscroll(on: Boolean) { listener?.onAutoscroll(on) }
    }

    @SuppressLint("SetJavaScriptEnabled")
    val view: WebView = WebView(context.applicationContext).apply {
        val loader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context.applicationContext))
            .build()
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.textZoom = 100
        settings.setSupportZoom(false)
        settings.builtInZoomControls = false
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        isVerticalScrollBarEnabled = true
        scrollBarStyle = View.SCROLLBARS_INSIDE_OVERLAY
        overScrollMode = View.OVER_SCROLL_NEVER
        isFocusable = true
        isFocusableInTouchMode = true
        layoutDirection = View.LAYOUT_DIRECTION_RTL
        addJavascriptInterface(ReaderBridge { relay }, "SiduriHost")
        webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                loader.shouldInterceptRequest(request.url)

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
        }
        loadUrl("https://appassets.androidplatform.net/assets/siddur/reader.html")
    }
    private fun markReady() {
        ready = true
        pending.forEach { view.evaluateJavascript(it, null) }
        pending.clear()
    }

    fun js(code: String) {
        if (ready) view.evaluateJavascript(code, null) else pending += code
    }

    fun open(params: JSONObject) {
        pending.removeAll { it.startsWith("SiduriReader.open(") }
        js("SiduriReader.open(${JSONObject.quote(params.toString())})")
    }

    fun setDisplay(d: JSONObject) = js("SiduriReader.setDisplay(${JSONObject.quote(d.toString())})")
    fun page(dir: Int) = js("SiduriReader.page($dir)")
    fun scrollBy(px: Int) = js("SiduriReader.scrollBy($px)")
    fun jump(anchor: String) = js("SiduriReader.jump(${JSONObject.quote(anchor)})")
    fun autoscroll(on: Boolean) = js("SiduriReader.autoscroll($on)")
    fun toggleAutoscroll() = js("SiduriReader.toggleAutoscroll()")
    fun setSpeed(level: Int) = js("SiduriReader.setSpeed($level)")

    fun detach() { (view.parent as? ViewGroup)?.removeView(view) }
}
