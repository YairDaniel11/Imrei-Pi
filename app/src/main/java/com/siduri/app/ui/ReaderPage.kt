package com.siduri.app.ui

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.Vibrator
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.siduri.app.MainActivity
import com.siduri.app.Overrides
import com.siduri.app.data.AppSettings
import com.siduri.app.data.alertFor
import com.siduri.app.data.toggleAlertFor
import com.siduri.app.prayer.DayModel
import com.siduri.app.prayer.Prayer
import com.siduri.app.reader.AlertClock
import com.siduri.app.util.LocalDate

/**
 * The prayer: the reader WebView over the whole page, a small clock in full screen,
 * and a toolbar (OK / menu key, or a tap in the middle) with everything reachable by keys.
 */
class ReaderPage(act: MainActivity, val prayer: Prayer, initial: Overrides, val date: LocalDate) : Page(act) {
    private val reader = act.reader
    private val handler = Handler(Looper.getMainLooper())
    private var overrides = initial

    private var title = prayer.title
    private var nav: List<NavItem> = emptyList()
    private var section = ""
    private var sectionAnchor = ""
    private var auto = false
    private var menuOpen = false
    private var opened = false

    private var frame: FrameLayout? = null
    private var toolbar: View? = null
    private var clock: TextView? = null
    private var sectionLabel: TextView? = null
    private var autoButton: TextView? = null
    private var lastDisplay: String? = null

    private val eff: AppSettings get() = overrides.apply(s)
    private val theme: Theme get() = act.themeFor(eff)
    private val colors: ReaderColors get() = readerColors(eff, theme)

    // ---------- views ----------

    override fun build(): View {
        val f = object : FrameLayout(act) {
            // two fingers: pinch to change the font size; one finger goes on to the page
            override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
                poke()
                if (menuOpen) return false
                pinch.onTouchEvent(ev)
                return ev.pointerCount > 1
            }
            override fun onTouchEvent(ev: MotionEvent): Boolean { pinch.onTouchEvent(ev); return true }
        }
        f.setBackgroundColor(colors.bg)
        reader.detach()
        reader.view.setBackgroundColor(colors.bg)
        f.addView(reader.view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        clock = ui.text("", 11f, colors.text, bold = true, lines = 1).apply {
            background = ui.rounded(colors.bg, 6, 1, Ui.blend(colors.instr, colors.bg, 0.4f))
            setPadding(ui.dp(5), ui.dp(1), ui.dp(5), ui.dp(1))
        }
        f.addView(clock, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.TOP or Gravity.LEFT).apply { setMargins(ui.dp(2), ui.dp(2), 0, 0) })
        frame = f
        toolbar = null
        if (menuOpen) showMenu(false)
        updateClock()
        return f
    }

    private fun buildToolbar(): View = with(ui) {
        val wrap = FrameLayout(act)
        // a tap outside the bars closes them
        wrap.addView(View(act).apply { setOnClickListener { closeMenu() } },
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val top = vertical().apply {
            setBackgroundColor(Ui.blend(t.surface, t.bg, 0.1f))
            setPadding(dp(4), dp(4), dp(4), dp(6))
        }
        val r1 = horizontal()
        r1.addView(iconButton("→", "חזרה", "rb:back") { back() })
        val titles = vertical().apply { setPadding(dp(6), 0, dp(6), 0) }
        titles.add(text(title, titleSp, t.text, bold = true, lines = 1))
        sectionLabel = text(section, subSp, accentText(), lines = 1)
        titles.add(sectionLabel!!)
        r1.addView(titles, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        r1.addView(iconButton("×", "סגירת הסרגל", "rb:close") { closeMenu() })
        top.add(r1)

        val r2 = horizontal()
        r2.addView(iconButton("▲", "כותרת קודמת", "rb:hprev") { reader.heading(-1) })
        r2.addView(button("קטעים", key = "rb:nav") { showNav() }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            setMargins(dp(4), 0, dp(4), 0)
        })
        r2.addView(iconButton("▼", "כותרת הבאה", "rb:hnext") { reader.heading(1) })
        top.add(r2, top = 4)

        val r3 = horizontal()
        r3.addView(button(if (theme.dark) "ערכה: ${theme.label}" else "ערכה: ${theme.label}", key = "rb:theme") { cycleTheme() },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(4) })
        val alertOn = eff.alertFor(prayer.id)
        r3.addView(button(if (alertOn) "ערנות: פועל" else "ערנות: כבוי", key = "rb:alert") { toggleAlert() },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        top.add(r3, top = 4)
        wrap.addView(top, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP))

        val bottom = horizontal().apply {
            setBackgroundColor(Ui.blend(t.surface, t.bg, 0.1f))
            setPadding(dp(4), dp(6), dp(4), dp(4))
        }
        // RTL: font on the right, scrolling on the left
        bottom.addView(iconButton("א+", "הגדלת גופן", "rb:f+") { font(2) })
        bottom.addView(text("${eff.fontSize}", subSp, t.text).apply { gravity = Gravity.CENTER; minWidth = dp(26) })
        bottom.addView(iconButton("א−", "הקטנת גופן", "rb:f-") { font(-2) })
        bottom.addView(View(act), LinearLayout.LayoutParams(0, 1, 1f))
        bottom.addView(iconButton("+", "גלילה מהירה יותר", "rb:s+") { speed(1) })
        bottom.addView(text("${eff.scrollSpeed}", subSp, t.text).apply { gravity = Gravity.CENTER; minWidth = dp(22) })
        bottom.addView(iconButton("−", "גלילה איטית יותר", "rb:s-") { speed(-1) })
        val ab = iconButton(if (auto) "❚❚" else "▶", "גלילה אוטומטית", "rb:auto") { reader.toggleAutoscroll(); closeMenu() }
        autoButton = ab
        bottom.addView(ab, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(4) })
        wrap.addView(bottom, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
        wrap
    }

    private fun showMenu(focus: Boolean = true) {
        val f = frame ?: return
        menuOpen = true
        toolbar?.let { f.removeView(it) }
        val tb = buildToolbar()
        toolbar = tb
        f.addView(tb, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        clock?.visibility = View.GONE
        // OK right after opening closes it again; the arrows move to the other buttons
        if (focus) tb.findViewWithTag<View>("rb:close")?.requestFocus()
    }

    private fun closeMenu() {
        menuOpen = false
        toolbar?.let { frame?.removeView(it) }
        toolbar = null
        updateClock()
        reader.view.requestFocus()
    }

    private fun refreshMenu() {
        if (!menuOpen) return
        val tag = act.currentFocus?.tag
        showMenu(false)
        (tag?.let { toolbar?.findViewWithTag<View>(it) } ?: toolbar?.findViewWithTag("rb:close"))?.requestFocus()
    }

    private fun showNav() {
        if (nav.isEmpty()) { ui.toast("אין כותרות בתפילה זו"); return }
        val cur = nav.indexOfFirst { it.anchor == sectionAnchor }
        ui.choose("מעבר לקטע", nav.map { it.label }, cur) { i ->
            reader.jump(nav[i].anchor)
            closeMenu()
        }
    }

    // ---------- pinch ----------

    private var pinchBase = 0
    private var pinchSize = 0
    private var pinchScale = 1f
    private val pinch by lazy {
        android.view.ScaleGestureDetector(act, object : android.view.ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleBegin(d: android.view.ScaleGestureDetector): Boolean {
                pinchBase = eff.fontSize; pinchSize = pinchBase; pinchScale = 1f
                return true
            }
            override fun onScale(d: android.view.ScaleGestureDetector): Boolean {
                pinchScale *= d.scaleFactor
                val v = Math.round(pinchBase * pinchScale).coerceIn(12, 60)
                if (v != pinchSize) {
                    pinchSize = v
                    reader.setDisplay(org.json.JSONObject().put("fontSize", v))
                }
                return true
            }
            override fun onScaleEnd(d: android.view.ScaleGestureDetector) {
                if (pinchSize != pinchBase) {
                    overrides = overrides.copy(fontSize = null)
                    val v = pinchSize
                    save { it.copy(fontSize = v) }
                }
            }
        })
    }

    // ---------- actions ----------

    private fun font(d: Int) {
        val v = (eff.fontSize + d).coerceIn(12, 60)
        overrides = overrides.copy(fontSize = null)
        save { it.copy(fontSize = v) }
    }

    private fun speed(d: Int) {
        val v = (eff.scrollSpeed + d).coerceIn(1, 10)
        reader.setSpeed(v)
        save { it.copy(scrollSpeed = v) }
    }

    private fun cycleTheme() {
        val next = Themes.next(theme)
        overrides = overrides.copy(theme = null)
        save { it.copy(theme = next.id) }
        ui.toast("ערכת נושא: ${next.label}")
    }

    private fun toggleAlert() {
        val on = !eff.alertFor(prayer.id)
        val ids = com.siduri.app.prayer.allPrayers(s).map { it.id }
        save { it.toggleAlertFor(prayer.id, ids) }
        ui.toast(if (on) "שמירת ערנות פעילה בתפילה זו" else "שמירת ערנות כבויה בתפילה זו")
    }

    private fun setSpeedAndRun(level: Int) {
        reader.setSpeed(level)
        reader.autoscroll(true)
        save { it.copy(scrollSpeed = level) }
    }

    // ---------- life cycle ----------

    private val listener = object : ReaderBridge.Listener {
        override fun onReady() {}
        override fun onLoaded(t: String, n: List<NavItem>) {
            if (t.isNotBlank()) title = t
            nav = n
            refreshMenu()
        }
        override fun onError(message: String) { ui.toast("לא ניתן היה להציג את התפילה") }
        override fun onTapCenter() { if (menuOpen) closeMenu() else showMenu() }
        override fun onAutoscroll(on: Boolean) {
            auto = on
            autoButton?.text = if (on) "❚❚" else "▶"
            restartAlert()
        }
        override fun onSection(anchor: String, label: String) {
            sectionAnchor = anchor; section = label
            sectionLabel?.text = label
        }
        override fun onActivity() { poke() }
    }

    override fun onShown() {
        reader.listener = listener
        val e = eff
        act.setReaderWindow(true, e.keepScreenOn, e.fullScreen)
        if (!opened) {
            opened = true
            val day = DayModel.compute(s)
            reader.setDisplay(displayJson(e, colors))
            reader.open(openJson(e, colors, prayer, date, day.place.israel, e.autoScroll, overrides.section))
            lastDisplay = displayJson(e, colors).toString()
        } else applyDisplay()
        reader.view.requestFocus()
        handler.removeCallbacks(clockTick); handler.post(clockTick)
        restartAlert()
    }

    override fun onHidden() {
        if (reader.listener === listener) reader.listener = null
        reader.autoscroll(false)
        handler.removeCallbacksAndMessages(null)
        buzz.stop()
        act.setReaderWindow(false, false, false)
    }

    private fun applyDisplay() {
        val d = displayJson(eff, colors)
        if (d.toString() != lastDisplay) {
            lastDisplay = d.toString()
            reader.view.setBackgroundColor(colors.bg)
            frame?.setBackgroundColor(colors.bg)
            reader.setDisplay(d)
        }
    }

    override fun onSettingsChanged() {
        val e = eff
        applyDisplay()
        act.setReaderWindow(true, e.keepScreenOn, e.fullScreen)
        refreshMenu()
        updateClock()
        restartAlert()
    }

    // ---------- clock ----------

    private val clockTick = object : Runnable {
        override fun run() {
            updateClock()
            handler.postDelayed(this, 60_000L - System.currentTimeMillis() % 60_000L + 50)
        }
    }

    private fun updateClock() {
        val c = clock ?: return
        val e = eff
        c.visibility = if (e.fullScreen && e.clock && !menuOpen) View.VISIBLE else View.GONE
        c.text = java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(java.util.Date())
        c.setTextColor(colors.text)
        c.background = ui.rounded(colors.bg, 6, 1, Ui.blend(colors.instr, colors.bg, 0.4f))
    }

    // ---------- שמירת ערנות ----------

    private val buzz by lazy { Buzzer(act) }
    private var alertClock: AlertClock? = null

    private fun poke() { alertClock?.poke(SystemClock.elapsedRealtime()) }

    private val alertTick = object : Runnable {
        override fun run() {
            val c = alertClock ?: return
            val now = SystemClock.elapsedRealtime()
            if (!act.hasWindowFocus()) c.poke(now)
            when (c.step(now)) {
                AlertClock.Cmd.START -> buzz.start()
                AlertClock.Cmd.STOP -> buzz.stop()
                AlertClock.Cmd.NONE -> {}
            }
            if (!c.buzzing) buzz.stop()
            handler.postDelayed(this, 500)
        }
    }

    private fun restartAlert() {
        handler.removeCallbacks(alertTick)
        buzz.stop()
        val e = eff
        alertClock = if (e.alertFor(prayer.id) && !auto) {
            AlertClock(e.alertMinutes * 60_000L, e.alertSeconds * 1000L, SystemClock.elapsedRealtime())
        } else null
        if (alertClock != null) handler.postDelayed(alertTick, 500)
    }

    // ---------- keys ----------

    override fun onBack(): Boolean {
        if (menuOpen) { closeMenu(); return true }
        return false
    }

    /**
     * Volume keys, as chosen in the settings: turn pages, change the autoscroll speed
     * (up starts it; down at the slowest stops it), scroll lines, or keep the volume.
     */
    private fun volumeKey(up: Boolean, down: Boolean, st: AppSettings): Boolean {
        when (st.volumeKeys) {
            "page" -> if (down) reader.page(if (up) -1 else 1)
            "lines" -> if (down) reader.scrollLines(if (up) -st.keyScrollLines else st.keyScrollLines)
            "speed" -> if (down) {
                if (!auto) {
                    if (up) { reader.autoscroll(true); ui.toast("גלילה אוטומטית · מהירות ${st.scrollSpeed}") }
                } else if (!up && st.scrollSpeed <= 1) {
                    reader.autoscroll(false); ui.toast("הגלילה נעצרה")
                } else {
                    val v = (st.scrollSpeed + if (up) 1 else -1).coerceIn(1, 10)
                    reader.setSpeed(v)
                    save { it.copy(scrollSpeed = v) }
                    ui.toast("מהירות $v")
                }
            }
            else -> return false
        }
        return true
    }

    /** The key map. The "מקשים" settings page shows it to the user. */
    override fun onKey(e: KeyEvent): Boolean {
        poke()
        val code = e.keyCode
        val down = e.action == KeyEvent.ACTION_DOWN
        val st = eff
        if (menuOpen) {
            // on keypad phones these also close the toolbar; everything else moves between its buttons
            if (code == KeyEvent.KEYCODE_STAR || code == KeyEvent.KEYCODE_POUND || code == KeyEvent.KEYCODE_0 || code == KeyEvent.KEYCODE_MENU) {
                if (!down) closeMenu()
                return true
            }
            return when (code) {
                KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_UP -> volumeKey(code == KeyEvent.KEYCODE_VOLUME_UP, down, st)
                else -> false
            }
        }
        val digit = code - KeyEvent.KEYCODE_0
        return when {
            code == KeyEvent.KEYCODE_VOLUME_DOWN || code == KeyEvent.KEYCODE_VOLUME_UP -> volumeKey(code == KeyEvent.KEYCODE_VOLUME_UP, down, st)
            code == KeyEvent.KEYCODE_DPAD_DOWN -> { if (down) reader.scrollLines(st.keyScrollLines); true }
            code == KeyEvent.KEYCODE_DPAD_UP -> { if (down) reader.scrollLines(-st.keyScrollLines); true }
            code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_PAGE_DOWN -> { if (down) reader.page(1); true }
            code == KeyEvent.KEYCODE_DPAD_RIGHT || code == KeyEvent.KEYCODE_PAGE_UP -> { if (down) reader.page(-1); true }
            Ui.isOk(code) || code == KeyEvent.KEYCODE_MENU -> {
                if (!down && e.eventTime - e.downTime < 800) showMenu()
                true
            }
            code == KeyEvent.KEYCODE_STAR -> { if (down && e.repeatCount == 0) reader.toggleAutoscroll(); true }
            // # = next heading; hold = previous heading
            code == KeyEvent.KEYCODE_POUND -> {
                if (down && e.repeatCount == 1) reader.heading(-1)
                if (!down && e.eventTime - e.downTime < 400) reader.heading(1)
                true
            }
            digit in 0..9 && st.digitSpeedKeys -> {
                if (down && e.repeatCount == 0) { if (digit == 0) reader.autoscroll(false) else setSpeedAndRun(digit) }
                true
            }
            digit in 0..9 -> {
                // without speed keys: 2/8 headings, 4/6 pages (RTL: 4 = forward)
                if (down) when (digit) {
                    2 -> reader.heading(-1)
                    8 -> reader.heading(1)
                    4 -> reader.page(1)
                    6 -> reader.page(-1)
                }
                digit == 2 || digit == 4 || digit == 6 || digit == 8
            }
            else -> false
        }
    }
}

/** Repeating vibration for שמירת ערנות. */
class Buzzer(context: Context) {
    @Suppress("DEPRECATION")
    private val vib: Vibrator? = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    private var on = false
    private val pattern = longArrayOf(0, 600, 300)

    fun start() {
        val v = vib ?: return
        on = true
        runCatching {
            // alarm usage: still vibrates when touch vibration is turned off on the device
            if (Build.VERSION.SDK_INT >= 26) {
                @Suppress("DEPRECATION")
                v.vibrate(android.os.VibrationEffect.createWaveform(pattern, 0),
                    android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_ALARM).build())
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(pattern, 0)
            }
        }
    }

    fun stop() {
        if (on) runCatching { vib?.cancel() }
        on = false
    }
}
