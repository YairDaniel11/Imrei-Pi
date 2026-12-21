package com.siduri.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.widget.TextView
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ScrollView
import com.siduri.app.data.AppSettings
import com.siduri.app.data.AutoRule
import com.siduri.app.data.SettingsRepo
import com.siduri.app.data.Store
import com.siduri.app.prayer.DayModel
import com.siduri.app.prayer.OpenRequest
import com.siduri.app.prayer.Prayer
import com.siduri.app.prayer.Prayers
import com.siduri.app.prayer.findPrayer
import com.siduri.app.prayer.isAssurBemelacha
import com.siduri.app.reminders.Scheduler
import com.siduri.app.ui.HomePage
import com.siduri.app.ui.Page
import com.siduri.app.ui.ReaderPage
import com.siduri.app.ui.ReaderWeb
import com.siduri.app.ui.Theme
import com.siduri.app.ui.Themes
import com.siduri.app.ui.Ui
import com.siduri.app.ui.openJson
import com.siduri.app.ui.readerColors
import com.siduri.app.util.LocalDate
import com.siduri.app.zmanim.sundayFirstDow
import java.util.Calendar
import kotlin.concurrent.thread

/** Session-only display changes from an auto-open rule. */
data class Overrides(
    val theme: String? = null,
    val fontSize: Int? = null,
    val autoScroll: Boolean? = null,
    val section: String? = null,
) {
    fun apply(s: AppSettings) = s.copy(
        theme = theme ?: s.theme,
        fontSize = fontSize ?: s.fontSize,
        autoScroll = autoScroll ?: s.autoScroll,
    )

    companion object {
        fun of(r: AutoRule) = Overrides(r.theme, r.fontSize, r.autoScroll, r.section)
    }
}

/**
 * The only activity. Pages (home, prayer, settings …) are plain views on a stack, so the
 * app runs on Android 4.4 and every control can be reached with the keypad.
 */
class MainActivity : Activity() {

    lateinit var repo: SettingsRepo
        private set
    /**
     * The prayer page (one WebView for the whole app). Made right after the first screen is up,
     * not before it, so the app opens at once; it then prepares the prayer of this hour.
     */
    val reader: ReaderWeb by lazy { ReaderWeb(this).also { warm(it) } }
    var settings: AppSettings = AppSettings()
        private set
    var theme: Theme = Themes.LIGHT
        private set
    /** Made in onCreate: a Ui reads the resources, which an activity has only once it is attached. */
    lateinit var ui: Ui
        private set

    private val stack = ArrayList<Page>()
    private lateinit var root: FrameLayout
    private val views = HashMap<Page, View>()
    private val listener: (AppSettings) -> Unit = { onSettings(it) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        repo = SettingsRepo(this)
        settings = repo.get()
        applyTheme()
        root = FrameLayout(this).apply { layoutDirection = View.LAYOUT_DIRECTION_RTL }
        setContentView(root)
        Store.addListener(listener)
        stack.add(HomePage(this))
        handleIntent(intent, fresh = savedInstanceState == null)
        if (root.childCount == 0) showTop(null)
        if (savedInstanceState == null) CrashLog.take(this)?.let { showCrash(it) }
        root.postDelayed({ if (!isFinishing) reader }, 300)
        thread(name = "reschedule") { runCatching { Scheduler.rescheduleAll(this) } }
    }

    /** The previous run crashed: show what happened, so the user can send it. */
    private fun showCrash(text: String) {
        val body = ui.vertical().apply {
            addView(ui.note("האפליקציה נסגרה בפעם הקודמת בגלל שגיאה. כדאי לצלם את המסך הזה ולשלוח אותו, כדי שאפשר יהיה לתקן."))
            addView(TextView(this@MainActivity).apply {
                this.text = text
                textSize = 11f
                setTextColor(theme.sub)
                setTextIsSelectable(true)
                layoutDirection = View.LAYOUT_DIRECTION_LTR
                textDirection = View.TEXT_DIRECTION_LTR
                setPadding(ui.dp(8), ui.dp(4), ui.dp(8), ui.dp(4))
            })
        }
        root.post { if (!isFinishing) ui.dialog("שגיאה בפעם הקודמת", body) }
    }

    override fun onDestroy() {
        Store.removeListener(listener)
        super.onDestroy()
    }

    // ---------- theme ----------

    /** The theme in force now ("sun" turns dark between sunset and dawn). */
    fun themeFor(s: AppSettings): Theme {
        val night = runCatching { DayModel.compute(s).current == "svc:maariv" }.getOrDefault(false)
        val systemDark = Build.VERSION.SDK_INT >= 29 &&
            (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        return Themes.resolve(s.theme, night, systemDark)
    }

    private fun applyTheme(): Boolean {
        val t = themeFor(settings)
        val accent = Themes.accent(t, settings.uiColor)
        val changed = !::ui.isInitialized || t != theme || accent != ui.accent
        theme = t
        ui = Ui(this, t, accent)
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(t.bg))
        if (Build.VERSION.SDK_INT >= 21) {
            window.statusBarColor = t.surface
            window.navigationBarColor = t.bg
        }
        if (Build.VERSION.SDK_INT >= 23) {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = if (t.dark) 0 else View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        }
        return changed
    }

    private fun onSettings(s: AppSettings) {
        settings = s
        if (applyTheme()) {
            views.clear()
            showTop(captureFocus())
        } else stack.lastOrNull()?.onSettingsChanged()
        com.siduri.app.widget.Widgets.updateAll(this)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (applyTheme()) { views.clear(); showTop(captureFocus()) }
    }

    // ---------- the page stack ----------

    private data class Focus(val tag: Any?, val scroll: Int)

    private fun captureFocus(): Focus {
        val f = currentFocus
        val sv = root.findViewWithTag<View>("scroll") as? ScrollView
        return Focus(f?.tag, sv?.scrollY ?: 0)
    }

    private fun showTop(restore: Focus?) {
        val page = stack.last()
        val v = views[page] ?: page.build().also { views[page] = it }
        if (v.parent !== root) {
            (v.parent as? android.view.ViewGroup)?.removeView(v)
            root.removeAllViews()
            root.addView(v, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        }
        page.onShown()
        v.post {
            val sv = v.findViewWithTag<View>("scroll") as? ScrollView
            if (restore != null && sv != null) sv.scrollTo(0, restore.scroll)
            val target = restore?.tag?.let { v.findViewWithTag<View>(it) }
            if (target != null && target.isFocusable) target.requestFocus()
            else if (currentFocus == null || currentFocus?.let { isInside(it, v) } != true) firstFocusable(v)?.requestFocus()
        }
    }

    private fun isInside(child: View, parent: View): Boolean {
        var p: Any? = child
        while (p is View) { if (p === parent) return true; p = p.parent }
        return false
    }

    /** The first focusable view below the top bar, else the first at all. */
    private fun firstFocusable(v: View): View? {
        val all = v.getFocusables(View.FOCUS_FORWARD)
        return all.firstOrNull { it.tag != "back" && (it.tag as? String)?.startsWith("ib:") != true } ?: all.firstOrNull()
    }

    private val focusByPage = HashMap<Page, Focus>()

    fun push(p: Page) {
        stack.lastOrNull()?.let { focusByPage[it] = captureFocus(); it.onHidden() }
        stack.add(p)
        showTop(null)
    }

    /** Opened by the assistant: back from that prayer goes back to the assistant. */
    private var backToCaller = false

    fun pop() {
        if (stack.size <= 1) { finish(); return }
        val gone = stack.removeAt(stack.lastIndex)
        gone.onHidden()
        views.remove(gone)
        val top = stack.last()
        showTop(focusByPage.remove(top))
        if (backToCaller && stack.size == 1) { backToCaller = false; moveTaskToBack(true) }
    }

    /** Rebuilds a page after a change, keeping the focused row and the scroll position. */
    fun rebuild(p: Page) {
        val top = stack.lastOrNull() === p
        val f = if (top) captureFocus() else null
        views.remove(p)
        if (top) showTop(f)
    }

    fun top(): Page? = stack.lastOrNull()

    fun home() {
        while (stack.size > 1) { val g = stack.removeAt(stack.lastIndex); g.onHidden(); views.remove(g) }
        if (::root.isInitialized && root.childCount > 0) showTop(null)
    }

    // ---------- opening prayers ----------

    fun openPrayer(p: Prayer, overrides: Overrides = Overrides(), date: LocalDate? = null) {
        if (p.isShortcut) { openRequest(OpenRequest(null, p.id.removePrefix("go:"))); return }
        val day = DayModel.compute(settings)
        val d = date ?: day.dateFor(p)
        if (day.restDay || isAssurBemelacha(d, day.place.israel)) {
            ui.toast("בשבת וביום טוב האפליקציה אינה מציגה תפילות")
            return
        }
        push(ReaderPage(this, p, overrides, d))
    }

    private var stoppedAt = 0L

    override fun onStop() {
        super.onStop()
        stoppedAt = System.currentTimeMillis()
    }

    /** Coming back to the app after a while counts as a new launch for auto-open rules. */
    override fun onStart() {
        super.onStart()
        if (stoppedAt > 0 && System.currentTimeMillis() - stoppedAt > 3 * 60_000) {
            if (applyTheme()) { views.clear(); showTop(captureFocus()) }
            if (stack.size == 1) {
                val rule = matchingRule(settings)
                val p = rule?.let { findPrayer(settings, it.prayerId) }
                if (rule != null && p != null) openPrayer(p, Overrides.of(rule))
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent, fresh = true)
    }

    /** Widget / notification links, requests from the assistant, then auto-open rules for a plain launch. */
    private fun handleIntent(intent: Intent?, fresh: Boolean) {
        if (!fresh || intent == null) return
        val s = settings
        if (intent.action == ACTION_OPEN_ITEM || intent.action == ACTION_OPEN) {
            val req = OpenRequest.parse(
                intent.getStringExtra("id") ?: intent.getStringExtra(EXTRA_SECTION)?.let { "section=$it" }
                    ?: intent.getStringExtra(EXTRA_PRAYER)?.let { "prayer=$it" },
                intent.getStringExtra("text"),
            )
            home()
            if (req == null) ui.toast("לא הבנתי איזו תפילה לפתוח")
            else { backToCaller = intent.getStringExtra("source") != null; openRequest(req) }
            return
        }
        val explicit = intent.getStringExtra(EXTRA_PRAYER)
        val day = DayModel.compute(s)
        val prayer: Prayer? = when {
            explicit == CURRENT -> Prayers.byId(day.current)
            explicit != null -> findPrayer(s, explicit)
            else -> null
        }
        if (prayer != null) {
            home()
            if (!day.restDay && !day.isForbidden(prayer)) openPrayer(prayer)
            return
        }
        if (intent.action == Intent.ACTION_MAIN && stack.size == 1) {
            val rule = matchingRule(s)
            val p = rule?.let { findPrayer(s, it.prayerId) }
            if (rule != null && p != null) openPrayer(p, Overrides.of(rule))
        }
    }

    /**
     * "ערבית" opens the prayer; "עלינו לשבח" opens that heading in the prayer said now
     * (by zmanim), or in the next one that has it; a heading that belongs to another
     * prayer ("שיר של יום") opens there, for today.
     */
    fun openRequest(req: OpenRequest) {
        val s = settings
        val day = DayModel.compute(s)
        if (day.restDay) { ui.toast("בשבת וביום טוב האפליקציה אינה מציגה תפילות"); return }
        val explicit: Prayer? = req.prayer?.let { if (it == "current") Prayers.byId(day.current) else findPrayer(s, it) }
        val section = req.section
        if (section == null) {
            if (explicit != null) openPrayer(explicit) else ui.toast("לא מצאתי את התפילה")
            return
        }
        if (explicit == null) OpenRequest.prayerByName(section, s)?.let { openPrayer(it); return }
        val order = if (explicit != null) listOf(explicit.id) else OpenRequest.searchOrder(day.current)
        val wait = ui.dialog(null, ui.note("מחפש את \"$section\"…"))
        fun dateFor(p: Prayer): LocalDate = when {
            explicit != null || p.id == day.current -> day.dateFor(p)
            p.id == "svc:maariv" -> day.nightDate
            else -> day.civilToday   // a part of another prayer: today's (שיר של יום of today)
        }
        fun tryAt(i: Int) {
            if (i >= order.size) {
                wait.dismiss()
                if (explicit != null) { ui.toast("לא מצאתי את \"$section\" ב${explicit.title}"); openPrayer(explicit) }
                else ui.toast("לא מצאתי את \"$section\" בתפילות היום")
                return
            }
            val p = Prayers.byId(order[i])
            if (p == null) { tryAt(i + 1); return }
            val date = dateFor(p)
            if (isAssurBemelacha(date, day.place.israel)) { tryAt(i + 1); return }
            val params = openJson(s, readerColors(s, theme), p, date, day.place.israel, false)
            reader.navFor(params) { items ->
                val idx = OpenRequest.matchLabel(section, items.map { it.first })
                if (idx < 0) tryAt(i + 1)
                else {
                    wait.dismiss()
                    val label = items[idx].first.replace(Regex("[\\u0591-\\u05C7]"), "").trim()
                    openPrayer(p, Overrides(section = label), date)
                }
            }
        }
        tryAt(0)
    }

    /** Builds the prayer of this hour in the background, so opening it is quick. */
    private fun warm(r: ReaderWeb) {
        runCatching {
            val s = settings
            val day = DayModel.compute(s)
            if (day.restDay) return
            val p = Prayers.byId(day.current) ?: return
            r.navFor(openJson(s, readerColors(s, theme), p, day.dateFor(p), day.place.israel, false)) { }
        }
    }

    private fun matchingRule(s: AppSettings): AutoRule? {
        val now = Calendar.getInstance()
        val dow = LocalDate.now().sundayFirstDow()
        val min = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        val day = DayModel.compute(s)
        return s.rules.firstOrNull { r ->
            r.matches(dow, min) && findPrayer(s, r.prayerId)?.let { !day.restDay && !day.isForbidden(it) } == true
        }
    }

    // ---------- results and permissions ----------

    private val results = HashMap<Int, (Int, Intent?) -> Unit>()
    private val permissions = HashMap<Int, (Boolean) -> Unit>()
    private var nextRequest = 100

    fun startForResult(i: Intent, cb: (Int, Intent?) -> Unit) {
        val code = nextRequest++
        results[code] = cb
        try {
            @Suppress("DEPRECATION")
            startActivityForResult(i, code)
        } catch (e: Exception) {
            results.remove(code)
            ui.toast("אין במכשיר אפליקציה שיכולה לעשות את זה")
        }
    }

    @Deprecated("Activity results; the newer API needs AndroidX")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        results.remove(requestCode)?.invoke(resultCode, data)
    }

    /** Asks for a runtime permission (Android 6+); before that every permission is granted at install. */
    fun withPermission(perm: String, cb: (Boolean) -> Unit) {
        if (Build.VERSION.SDK_INT < 23 || checkSelfPermission(perm) == android.content.pm.PackageManager.PERMISSION_GRANTED) { cb(true); return }
        val code = nextRequest++
        permissions[code] = cb
        requestPermissions(arrayOf(perm), code)
    }

    override fun onRequestPermissionsResult(requestCode: Int, perms: Array<out String>, grants: IntArray) {
        super.onRequestPermissionsResult(requestCode, perms, grants)
        permissions.remove(requestCode)?.invoke(grants.isNotEmpty() && grants[0] == android.content.pm.PackageManager.PERMISSION_GRANTED)
    }

    /** Notifications need a permission from Android 13. */
    fun ensureNotifications() {
        if (Build.VERSION.SDK_INT >= 33) withPermission("android.permission.POST_NOTIFICATIONS") { }
    }

    /** Re-resolves the theme (the automatic one turns dark at sunset). */
    fun refreshTheme() { if (applyTheme()) { views.clear(); showTop(captureFocus()) } }

    // ---------- keys ----------

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val top = stack.lastOrNull()
        if (top != null && top.onKey(event)) return true
        return super.dispatchKeyEvent(event)
    }

    @Deprecated("Back key; the newer callback API needs Android 13")
    override fun onBackPressed() {
        val top = stack.lastOrNull()
        if (top != null && top.onBack()) return
        if (stack.size > 1) pop() else @Suppress("DEPRECATION") super.onBackPressed()
    }

    /** Full screen and keep-screen-on while a prayer is open. */
    fun setReaderWindow(active: Boolean, keepOn: Boolean, fullScreen: Boolean) {
        val w = window
        if (active && fullScreen) {
            w.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
            @Suppress("DEPRECATION")
            w.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        } else {
            w.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
            @Suppress("DEPRECATION")
            w.decorView.systemUiVisibility = if (Build.VERSION.SDK_INT >= 23 && !theme.dark) View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR else 0
        }
        if (active && keepOn) w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else w.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    companion object {
        const val EXTRA_PRAYER = "prayer"
        const val EXTRA_SECTION = "section"
        const val CURRENT = "current"
        /** From the "עוזר אישי" assistant: open an item by id (see OpenRequest). */
        const val ACTION_OPEN_ITEM = "il.ozerishi.action.OPEN_ITEM"
        /** Our own: extras prayer / section / text. */
        const val ACTION_OPEN = "com.siduri.app.OPEN"

        fun intentFor(context: Context, prayerId: String): Intent =
            Intent(context, MainActivity::class.java)
                .putExtra(EXTRA_PRAYER, prayerId)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
}
