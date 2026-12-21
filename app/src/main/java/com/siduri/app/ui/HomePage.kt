package com.siduri.app.ui

import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import com.siduri.app.MainActivity
import com.siduri.app.prayer.DayModel
import com.siduri.app.prayer.Prayer
import com.siduri.app.prayer.orderedPrayers
import com.siduri.app.util.DayOfWeek
import com.siduri.app.zmanim.ZmanKey
import com.siduri.app.zmanim.ZmanimCalc
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** The main menu: the prayer of this hour first, then the rest by groups. Digits 1–9 open the first nine. */
class HomePage(act: MainActivity) : Page(act) {
    private val handler = Handler(Looper.getMainLooper())
    private var builtMinute = -1L
    private var prayers: List<Prayer> = emptyList()

    private val tick = object : Runnable {
        override fun run() {
            if (System.currentTimeMillis() / 60_000 != builtMinute) { act.refreshTheme(); act.rebuild(this@HomePage) }
            handler.postDelayed(this, 30_000)
        }
    }

    override fun onShown() { handler.removeCallbacks(tick); handler.postDelayed(tick, 30_000) }
    override fun onHidden() { handler.removeCallbacks(tick) }

    override fun build(): View {
        val now = Date()
        builtMinute = now.time / 60_000
        val day = DayModel.compute(s, now)
        prayers = orderedPrayers(s, day)
        val sub = listOfNotNull(day.dayInfo.takeIf { it.isNotBlank() }, nextZman(day, now)).joinToString(" · ")
        val actions = listOf(
            ui.button("זמנים", key = "home:zmanim") { act.push(ZmanimPage(act)) },
            ui.button("הגדרות", key = "home:settings") { act.push(SettingsPage(act)) },
        )
        val (frame, col) = ui.page(day.hebrewDate, sub, onBack = null, actions = actions)
        with(ui) {
            if (prayers.isEmpty()) {
                val card = vertical().apply {
                    background = rounded(t.surface, 18)
                    setPadding(dp(18), dp(22), dp(18), dp(22))
                    gravity = Gravity.CENTER
                }
                card.add(text(if (day.dayDate.dayOfWeek == DayOfWeek.SATURDAY) "שבת שלום" else "חג שמח", titleSp + 2, t.text, bold = true).apply { gravity = Gravity.CENTER })
                card.add(text("בשבת וביום טוב האפליקציה אינה מציגה תפילות.", bodySp, t.sub).apply { gravity = Gravity.CENTER }, top = 8)
                col.add(card, top = 8)
                return frame
            }
            col.add(currentCard(prayers.first()), bottom = 6)
            var group: String? = null
            prayers.drop(1).forEachIndexed { i, p ->
                if (p.group != group) { group = p.group; col.add(header(p.group)) }
                val n = i + 2
                col.add(row(p.title, null, if (n <= 9) "$n" else null, "prayer:${p.id}") { act.openPrayer(p) }, bottom = 3)
            }
            col.add(note("במקשים: 1–9 פותחים את התפילה במספר הזה, חצים לתנועה ואישור לפתיחה."), top = 8)
        }
        return frame
    }

    private fun currentCard(p: Prayer): View = with(ui) {
        val card = horizontal().apply {
            background = selectable(Ui.blend(t.surface, accent, 0.22f), 18)
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        val col = vertical()
        col.add(text("עכשיו · 1", subSp, t.sub))
        col.add(text(p.title, titleSp + 4, t.text, bold = true, lines = 1))
        card.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        card.addView(text("‹", titleSp + 8, accentText(), bold = true))
        focusable(card, "prayer:${p.id}") { act.openPrayer(p) }
        card
    }

    override fun onKey(e: KeyEvent): Boolean {
        val d = e.keyCode - KeyEvent.KEYCODE_1
        if (d in 0..8 && e.action == KeyEvent.ACTION_UP && !e.isLongPress) {
            prayers.getOrNull(d)?.let { act.openPrayer(it); return true }
        }
        return d in 0..8 && prayers.size > d
    }

    private fun nextZman(day: DayModel, now: Date): String? {
        val keys = setOf(
            ZmanKey.ALOS, ZmanKey.SUNRISE, ZmanKey.SOF_SHMA_GRA, ZmanKey.SOF_TFILA_GRA, ZmanKey.CHATZOS,
            ZmanKey.MINCHA_GEDOLA, ZmanKey.PLAG, ZmanKey.CANDLES, ZmanKey.SUNSET, ZmanKey.TZEIT,
        )
        val list = ZmanimCalc.zmanim(day.civilToday, day.place) + ZmanimCalc.zmanim(day.civilToday.plusDays(1), day.place)
        val z = list.filter { it.key in keys && it.time.after(now) }.minByOrNull { it.time } ?: return null
        val f = SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = TimeZone.getTimeZone(day.place.tz) }
        return "${z.key.label} ${f.format(z.time)}"
    }
}
