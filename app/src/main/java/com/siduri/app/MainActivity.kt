package com.siduri.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ScrollView
import android.widget.TextView
import com.siduri.app.data.Prefs
import com.siduri.app.prayer.OpenRequest
import com.siduri.app.ui.HomePage
import com.siduri.app.ui.Page
import com.siduri.app.ui.ReaderPage
import com.siduri.app.ui.Theme
import com.siduri.app.ui.Themes
import com.siduri.app.ui.Ui
import kotlin.concurrent.thread

/**
 * The only activity. Pages (home, prayer, settings …) are plain views on a stack, so the app
 * runs on Android 4.4 and every control can be reached with the keypad.
 */
class MainActivity : Activity() {
    lateinit var prefs: Prefs; private set
    lateinit var ui: Ui; private set
    var theme: Theme = Themes.CLEAN_LIGHT; private set
    private lateinit var root: FrameLayout
    private val stack = ArrayList<Page>()
    private val views = HashMap<Page, View>()
    private val focusOf = HashMap<Page, Any?>()
    /** Opened by another app (the assistant): back from that prayer returns there. */
    private var backToCaller = false
    private val onPrefs: () -> Unit = { refresh(); Widgets.updateAllLater(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs.get(this)
        Siddur.init(this)
        applyTheme()
        root = FrameLayout(this).apply { layoutDirection = View.LAYOUT_DIRECTION_RTL }
        if (Build.VERSION.SDK_INT >= 35) root.fitsSystemWindows = true
        setContentView(root)
        prefs.addListener(onPrefs)
        stack.add(HomePage(this))
        showTop()
        if (savedInstanceState == null) {
            handleIntent(intent)
            CrashLog.take(this)?.let { showCrash(it) }
        }
    }

    override fun onDestroy() { prefs.removeListener(onPrefs); super.onDestroy() }

    override fun onPause() { inFront = false; top()?.onPause(); Widgets.updateAllLater(this); super.onPause() }

    override fun onResume() {
        super.onResume()
        inFront = hasWindowFocus()
        refreshTheme()
        top()?.onResume()
    }

    /** In front of the user: resumed, and no other window over it. */
    var inFront = false; private set

    override fun onUserInteraction() { super.onUserInteraction(); top()?.onUser() }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        inFront = hasFocus
        top()?.onWindowFocus(hasFocus)
    }

    // ---------- theme ----------

    fun day(): Day = Day.now(prefs)

    private fun applyTheme(): Boolean {
        val night = runCatching { day().current == Siddur.MAARIV }.getOrDefault(false)
        val systemDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val t = Themes.resolve(prefs.style, prefs.mode, night, systemDark)
        val changed = !::ui.isInitialized || t != theme || ui.showKeys != prefs.showKeys || ui.menuLeft != prefs.menuKeyLeft
        theme = t
        if (changed) ui = Ui(this, t, prefs.showKeys, prefs.menuKeyLeft)
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(t.bg))
        if (Build.VERSION.SDK_INT >= 21) {
            window.statusBarColor = t.surface
            window.navigationBarColor = t.bg
        }
        return changed
    }

    /** Settings changed: new theme, every page built again. */
    fun refresh() {
        applyTheme()
        val f = captureFocus()
        views.clear()
        showTop(f)
    }

    /** The day moved on (sunset, dawn): a new theme if it follows the sun. */
    fun refreshTheme() { if (applyTheme()) refresh() }

    // ---------- pages ----------

    fun top(): Page? = stack.lastOrNull()

    fun push(page: Page) {
        top()?.let { focusOf[it] = captureFocus(); it.onHidden() }
        stack.add(page)
        showTop()
    }

    fun pop() {
        if (stack.size <= 1) { finish(); return }
        val gone = stack.removeAt(stack.lastIndex)
        gone.onHidden()
        views.remove(gone); focusOf.remove(gone)
        if (backToCaller && stack.size == 1) { backToCaller = false; showTop(); moveTaskToBack(true); return }
        showTop(focusOf[top()])
    }

    /** Back to the home page. */
    fun home() {
        while (stack.size > 1) { val g = stack.removeAt(stack.lastIndex); g.onHidden(); views.remove(g) }
        showTop()
    }

    fun rebuild(page: Page) {
        val f = if (top() === page) captureFocus() else null
        views.remove(page)
        if (top() === page) showTop(f)
    }

    private fun showTop(focus: Any? = null) {
        val page = top() ?: return
        val v = views[page] ?: page.build().also { views[page] = it }
        if (v.parent !== root) {
            (v.parent as? ViewGroup)?.removeView(v)
            root.removeAllViews()
            root.addView(v, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
        page.onShown()
        v.post {
            val f = focus as? Pair<*, *>
            val sv = v.findViewWithTag<View>("scroll") as? ScrollView
            if (f != null && sv != null) sv.scrollTo(0, f.second as Int)
            val target = (f?.first as? String)?.let { v.findViewWithTag<View>(it) }
            if (target != null && target.isFocusable) target.requestFocus()
            else if (currentFocus == null || !isInside(currentFocus!!, v)) firstFocusable(v)?.requestFocus()
        }
    }

    private fun captureFocus(): Pair<String?, Int>? {
        val v = views[top()] ?: return null
        val sv = v.findViewWithTag<View>("scroll") as? ScrollView
        return (currentFocus?.tag as? String) to (sv?.scrollY ?: 0)
    }

    private fun isInside(child: View, parent: View): Boolean {
        var p: Any? = child
        while (p is View) { if (p === parent) return true; p = p.parent }
        return false
    }

    private fun firstFocusable(v: View): View? {
        if (v.isFocusable && v.visibility == View.VISIBLE && v.tag != "back") return v
        if (v is ViewGroup) for (i in 0 until v.childCount) firstFocusable(v.getChildAt(i))?.let { return it }
        return null
    }

    // ---------- keys ----------

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val top = top()
        if (top != null && top.onKey(event)) return true
        // the menu key does what the bar at the bottom says: on a page of rows, the row in focus
        if (event.keyCode == KeyEvent.KEYCODE_MENU && currentFocus !is android.widget.EditText) {
            if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) currentFocus?.performClick()
            return true
        }
        // 0 opens the prayer of this hour from every page (not while typing)
        if (event.keyCode == KeyEvent.KEYCODE_0 && top !is ReaderPage && currentFocus !is android.widget.EditText) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) go("now")
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    @Deprecated("Back key; the newer callback API needs Android 13")
    override fun onBackPressed() {
        val top = top() ?: return finish()
        if (top.onBack()) return
        pop()
    }

    // ---------- opening ----------

    /** Opens anything by its id: a prayer, "sec:<section>", "now", or a page ("page:zmanim"). */
    fun go(id: String) {
        when {
            id == "now" -> open(day().current)
            id.startsWith("sec:") -> openRequest(OpenRequest("current", id.removePrefix("sec:")))
            id == "page:tehillim" -> push(com.siduri.app.ui.TehillimPage(this))
            id == "page:more" -> push(com.siduri.app.ui.MorePage(this))
            id == "page:mine" -> push(com.siduri.app.ui.MinePage(this))
            id == "page:zmanim" -> push(com.siduri.app.ui.ZmanimPage(this))
            id == "page:calendar" -> push(com.siduri.app.ui.CalendarPage(this))
            id == "page:settings" -> push(com.siduri.app.ui.SettingsPage(this))
            else -> open(id)
        }
    }

    /** Opens a prayer by its catalog id, at a section if [section] names one. */
    fun open(id: String, section: String? = null) {
        push(ReaderPage(this, id, section))
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    /** Requests from "עוזר אישי" (il.ozerishi.action.OPEN_ITEM) and from widgets. */
    private fun handleIntent(intent: Intent?) {
        intent ?: return
        val action = intent.action
        if (action == ACTION_OPEN_ITEM || action == ACTION_OPEN) {
            val req = OpenRequest.parse(
                intent.getStringExtra("id") ?: intent.getStringExtra("section")?.let { "section=$it" }
                    ?: intent.getStringExtra("prayer")?.let { "prayer=$it" },
                intent.getStringExtra("text"))
            home()
            if (req == null) { ui.toast("לא הבנתי מה לפתוח"); return }
            backToCaller = intent.getStringExtra("source") != null
            openRequest(req)
        } else intent.getStringExtra(EXTRA_ITEM)?.let { home(); go(it) }
    }

    /**
     * A prayer named by the request, or a section: looked for in the prayer said now first
     * ("עלינו לשבח" at night opens the one of ערבית), then in the others of the day.
     */
    fun openRequest(req: OpenRequest) {
        val day = day()
        val prayer = req.prayer?.let { if (it == "current") day.current else it }
        if (req.section == null) { if (prayer != null) open(prayer); return }
        // a whole prayer named as a "section": "ברכת המזון", "תהילים"
        if (prayer == null) OpenRequest.idByName(req.section)?.let { open(it); return }
        thread(name = "find") {
            val order = if (prayer != null) listOf(prayer) else OpenRequest.searchOrder(day.current)
            var found: Pair<String, String>? = null
            for (svc in order) {
                val o = runCatching { Catalog.open(this, prefs, day, svc) }.getOrNull() ?: continue
                val i = OpenRequest.matchLabel(req.section!!, o.rendered.sections)
                if (i >= 0) { found = svc to o.rendered.sections[i]; break }
            }
            android.util.Log.i("siduri", "[siduri] request prayer=${req.prayer} section=${req.section} found=$found")
            runOnUiThread {
                when {
                    found != null -> open(found!!.first, found!!.second)
                    prayer != null -> { open(prayer); ui.toast("לא מצאתי את \"${req.section}\" בתפילה הזו") }
                    else -> ui.toast("לא מצאתי את \"${req.section}\"")
                }
            }
        }
    }

    /** The previous run crashed: show what happened, so the user can send it. */
    private fun showCrash(text: String) {
        val body = ui.vertical().apply {
            addView(ui.note("האפליקציה נסגרה בפעם הקודמת בגלל שגיאה. כדאי לצלם את המסך הזה ולשלוח אותו, כדי שאפשר יהיה לתקן."))
            addView(TextView(this@MainActivity).apply {
                this.text = text
                textSize = 11f
                setTextColor(theme.sub)
                layoutDirection = View.LAYOUT_DIRECTION_LTR
                textDirection = View.TEXT_DIRECTION_LTR
                setPadding(ui.dp(8), ui.dp(4), ui.dp(8), ui.dp(4))
            })
        }
        root.post { if (!isFinishing) ui.dialog("שגיאה בפעם הקודמת", body) }
    }

    /** Keep the screen on while a prayer is open (if the setting asks). */
    fun keepScreenOn(on: Boolean) {
        if (on && prefs.keepScreenOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    companion object {
        const val ACTION_OPEN_ITEM = "il.ozerishi.action.OPEN_ITEM"
        const val ACTION_OPEN = "com.siduri.app.OPEN"
        const val EXTRA_ITEM = "item"

        fun intentFor(ctx: Context, item: String): Intent = Intent(ctx, MainActivity::class.java)
            .setAction(Intent.ACTION_VIEW).putExtra(EXTRA_ITEM, item)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }
}
