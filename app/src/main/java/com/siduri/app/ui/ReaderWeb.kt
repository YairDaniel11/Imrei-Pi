package com.siduri.app.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import com.siduri.app.data.AppSettings
import com.siduri.app.prayer.Prayer
import com.siduri.app.prayer.Tehillim
import com.siduri.app.util.LocalDate
import org.json.JSONArray
import org.json.JSONObject

/** Colors the reader page uses, as CSS strings. */
data class ReaderColors(val bg: Int, val text: Int, val instr: Int, val accent: Int, val dark: Boolean)

fun readerColors(s: AppSettings, t: Theme): ReaderColors {
    val base = ReaderColors(t.readerBg, t.readerText, t.readerInstr, t.readerAccent, t.dark)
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
    .put("fontUrl", if (s.fontFile.isNotBlank()) devFontUrl(s.fontFile) else "")
    .put("margin", s.margin)
    .put("speed", s.scrollSpeed)
    .put("tapPage", s.tapPaging)
    .put(
        "colors", JSONObject()
            .put("bg", c.bg.css()).put("text", c.text.css()).put("instr", c.instr.css())
            .put("accent", c.accent.css()).put("subtle", c.accent.cssAlpha(0.14)).put("dark", c.dark),
    )

const val ORIGIN = "https://appassets.androidplatform.net/"
const val DEVFONT_PREFIX = ORIGIN + "devfont/"
private const val B64 = android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING

/** The file path travels base64-encoded so no slashes reach the URL path. */
fun devFontUrl(path: String): String =
    DEVFONT_PREFIX + android.util.Base64.encodeToString(path.toByteArray(), B64) + "." + path.substringAfterLast('.', "ttf")

fun openJson(s: AppSettings, c: ReaderColors, prayer: Prayer, date: LocalDate, israel: Boolean, autoscroll: Boolean, section: String? = null): JSONObject {
    val o = JSONObject()
        .put("nusach", s.nusach)
        .put("withMinyan", s.withMinyan)
        .put("purimDate", s.purimDate)
        .put("gender", s.gender)
        .put("isInIsrael", israel)
        .put("date", date.toString())
        .put("autoscroll", autoscroll)
        .put("display", displayJson(s, c))
    if (!section.isNullOrBlank()) o.put("section", section)
    when {
        prayer.isService -> o.put("service", prayer.engineId)
        prayer.isTehillim -> Tehillim.titleAndText(prayer.id, s, date, israel).let { (t, text) ->
            o.put("custom", JSONObject().put("title", t).put("text", text))
        }
        prayer.isCustom -> s.customPrayers.firstOrNull { it.id == prayer.engineId }?.let {
            o.put("custom", JSONObject().put("title", it.title).put("text", it.text))
        }
        else -> o.put("extra", prayer.engineId)
    }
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
        fun onSection(anchor: String, label: String) {}
        fun onNav(reqId: Int, items: List<Pair<String, String>>) {}
        fun onActivity() {}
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
    @JavascriptInterface fun onSection(anchor: String, label: String) { main.post { listener()?.onSection(anchor, label) } }
    @JavascriptInterface fun onActivity() { main.post { listener()?.onActivity() } }
    @JavascriptInterface fun onNav(reqId: Int, json: String) {
        val items = runCatching {
            val a = JSONArray(json)
            (0 until a.length()).map { a.getJSONObject(it).let { o -> o.getString("label") to o.optString("shown", o.getString("label")) } }
        }.getOrDefault(emptyList())
        main.post { listener()?.onNav(reqId, items) }
    }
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
        override fun onSection(anchor: String, label: String) { listener?.onSection(anchor, label) }
        override fun onNav(reqId: Int, items: List<Pair<String, String>>) { navCallbacks.remove(reqId)?.invoke(items) }
        override fun onActivity() { listener?.onActivity() }
    }
    private val navCallbacks = mutableMapOf<Int, (List<Pair<String, String>>) -> Unit>()
    private var navSeq = 0

    /** Section labels (raw, shown) of a prayer, without displaying it. */
    fun navFor(params: JSONObject, cb: (List<Pair<String, String>>) -> Unit) {
        val id = ++navSeq
        navCallbacks[id] = cb
        js("SiduriReader.navFor($id, ${JSONObject.quote(params.toString())})")
    }

    private val assets = Assets(context.applicationContext)

    @SuppressLint("SetJavaScriptEnabled")
    val view: WebView = WebView(context.applicationContext).apply {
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
            // The String versions exist on every Android version (the newer ones call them by default).
            @Deprecated("API 21 has a newer form; this one covers Android 4.4 too")
            override fun shouldInterceptRequest(view: WebView, url: String): WebResourceResponse? = assets.serve(url)

            @Deprecated("API 24 has a newer form; this one covers Android 4.4 too")
            override fun shouldOverrideUrlLoading(view: WebView, url: String) = true
        }
        loadUrl(ORIGIN + "assets/siddur/reader.html")
    }

    /** The page reports nothing within this time: show it to the user rather than wait forever. */
    val createdAt = android.os.SystemClock.elapsedRealtime()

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
    fun scrollLines(n: Int) = js("SiduriReader.scrollLines($n)")
    fun heading(dir: Int) = js("SiduriReader.heading($dir)")
    fun showSample(html: String) = js("SiduriReader.showSample(${JSONObject.quote(html)})")

    fun detach() { (view.parent as? ViewGroup)?.removeView(view) }
}

/**
 * Serves the reader page from the APK's assets at https://appassets.androidplatform.net/assets/…
 * (an https origin, so fonts and scripts load as on any web page), and a font file chosen by the
 * user at …/devfont/…: one imported into the app's files, or a system font. Nothing else is served.
 */
class Assets(private val context: Context) {
    fun serve(url: String): WebResourceResponse? {
        if (!url.startsWith(ORIGIN)) return null
        val path = url.substring(ORIGIN.length).substringBefore('?').substringBefore('#')
        return runCatching {
            when {
                path.startsWith("assets/") -> {
                    val name = android.net.Uri.decode(path.removePrefix("assets/"))
                    if (name.contains("..")) null
                    else WebResourceResponse(mime(name), if (isText(name)) "UTF-8" else null, context.assets.open(name))
                }
                path.startsWith("devfont/") -> deviceFont(path)
                else -> null
            }
        }.getOrNull() ?: WebResourceResponse("text/plain", "UTF-8", java.io.ByteArrayInputStream(ByteArray(0)))
    }

    private fun deviceFont(path: String): WebResourceResponse? {
        val encoded = path.substringAfterLast('/').substringBeforeLast('.')
        val decoded = runCatching { String(android.util.Base64.decode(encoded, B64)) }.getOrNull() ?: return null
        val f = java.io.File(decoded).canonicalFile
        val allowed = listOf(java.io.File(context.filesDir, "fonts").canonicalPath, "/system/fonts", "/product/fonts")
        if (allowed.none { f.path.startsWith("$it/") } || !f.isFile) return null
        return WebResourceResponse(mime(f.name), null, f.inputStream())
    }

    companion object {
        fun mime(name: String): String = when (name.substringAfterLast('.').lowercase()) {
            "html" -> "text/html"
            "js" -> "application/javascript"
            "css" -> "text/css"
            "json" -> "application/json"
            "ttf" -> "font/ttf"
            "otf" -> "font/otf"
            "woff" -> "font/woff"
            "woff2" -> "font/woff2"
            "svg" -> "image/svg+xml"
            "png" -> "image/png"
            else -> "application/octet-stream"
        }
        fun isText(name: String) = mime(name).let { it.startsWith("text/") || it.endsWith("javascript") || it.endsWith("json") }
    }
}

/** Sample text for the settings preview: heading, instruction, prayer lines with nikud and te'amim. */
const val SAMPLE_HTML = """<h3 class="s-section" id="p0">ברכות השחר</h3>
<div class="s-instruction"><div class="s-line">כשקם ממיטתו יאמר:</div></div>
<div class="s-seg"><div class="s-line"><span class="s-firstword">בָּרוּךְ</span> אַתָּה יְהֹוָה אֱלֹהֵינוּ מֶלֶךְ הָעוֹלָם, אֲשֶׁר נָתַן לַשֶּׂכְוִי בִינָה לְהַבְחִין בֵּין יוֹם וּבֵין לָיְלָה.</div></div>
<div class="s-seg"><div class="s-line"><span class="s-firstword">שְׁמַ֖ע</span> יִשְׂרָאֵ֑ל יְהֹוָ֥ה אֱלֹהֵ֖ינוּ יְהֹוָ֥ה ׀ אֶחָֽד׃</div></div>"""
