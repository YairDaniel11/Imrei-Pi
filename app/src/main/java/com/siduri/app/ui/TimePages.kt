package com.siduri.app.ui

import android.os.Build
import android.view.KeyEvent
import android.view.View
import android.widget.LinearLayout
import com.kosherjava.zmanim.hebrewcalendar.HebrewDateFormatter
import com.kosherjava.zmanim.hebrewcalendar.JewishCalendar
import com.siduri.app.MainActivity
import com.siduri.app.Reminders
import com.siduri.app.util.LocalDate
import com.siduri.app.zmanim.Cities
import com.siduri.app.zmanim.Place
import com.siduri.app.zmanim.ZmanimCalc
import com.siduri.app.zmanim.todayAt
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The zmanim of a day, with a reminder before any of them. 4/6 move a day. */
class ZmanimPage(act: MainActivity, private var date: LocalDate? = null) : Page(act) {
    override fun build(): View {
        val place = Place.from(p)
        val d = date ?: todayAt(place)
        val today = d == todayAt(place)
        val head = (if (today) "היום, " else "") + ZmanimCalc.hebrewDate(d, place.israel)
        val prev = ui.iconButton("›", "יום קודם", "z:prev") { move(-1) }
        val next = ui.iconButton("‹", "יום הבא", "z:next") { move(1) }
        val (frame, c) = ui.page("זמני היום", "$head · ${place.name}", { back() }, listOf(prev, next), Triple("תזכורת", "4/6 יום", "חזרה"))
        val info = ZmanimCalc.dayInfo(d, place.israel)
        if (info.isNotEmpty()) c.addView(ui.note(info))
        val fmt = SimpleDateFormat("H:mm", Locale.US).apply { timeZone = place.timeZone }
        val now = System.currentTimeMillis()
        var focus: View? = null
        for (z in ZmanimCalc.zmanim(d, place)) {
            val r = p.reminderFor(z.key.name)
            val sub = r?.let { if (it == 0) "תזכורת בזמן" else "תזכורת $it דקות לפני" }
            val row = ui.row(z.key.label, sub, fmt.format(z.time), "z:${z.key}") { remind(z.key.name, z.key.label) }
            if (today && focus == null && z.time.time > now) { focus = row; row.isSelected = true }
            c.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = ui.dp(3) })
        }
        c.addView(ui.header("מקום"))
        c.addView(ui.row("עיר", "הזמנים מחושבים לפי העיר, בלי GPS", place.name, "z:city") { chooseCity(act, ui) })
        c.addView(ui.note("לחיצה על זמן מוסיפה תזכורת לפניו בכל יום."))
        focus?.let { f -> f.post { f.requestFocus() } }
        return frame
    }

    private fun move(n: Int) {
        val place = Place.from(p)
        date = (date ?: todayAt(place)).plusDays(n)
        act.rebuild(this)
    }

    private fun remind(key: String, label: String) {
        val opts = listOf<Int?>(null, 0, 5, 10, 15, 20, 30, 45, 60)
        val names = opts.map { if (it == null) "בלי תזכורת" else if (it == 0) "בזמן" else "$it דקות לפני" }
        ui.choose("תזכורת: $label", names, opts.indexOf(p.reminderFor(key))) { i ->
            p.setReminder(key, opts[i])
            if (opts[i] != null) askNotifications(act)
            Reminders.schedule(act)
        }
    }

    override fun onKey(e: KeyEvent): Boolean {
        val first = e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0
        when (e.keyCode) {
            KeyEvent.KEYCODE_6 -> { if (first) move(1); return true }
            KeyEvent.KEYCODE_4 -> { if (first) move(-1); return true }
        }
        return false
    }

    companion object {
        fun chooseCity(act: MainActivity, ui: Ui) {
            val p = act.prefs
            val all = Cities.all
            ui.choose("עיר", all.map { it.name }, all.indexOfFirst { it.id == p.cityId }) { i ->
                p.cityId = all[i].id
                Reminders.schedule(act)
            }
        }

        /** Android 13 and up asks before an app shows notifications. */
        fun askNotifications(act: MainActivity) {
            if (Build.VERSION.SDK_INT >= 33 &&
                act.checkSelfPermission("android.permission.POST_NOTIFICATIONS") != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                act.requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 7)
            }
        }
    }
}

/** A Hebrew month, a row a day, with holidays and the parasha. 4/6 move a month; OK shows the day's zmanim. */
class CalendarPage(act: MainActivity) : Page(act) {
    /** Any day in the month shown. */
    private var anchor: LocalDate? = null

    override fun build(): View {
        val place = Place.from(p)
        val today = todayAt(place)
        val a = anchor ?: today
        val jc = ZmanimCalc.jewishCalendar(a, place.israel)
        val first = JewishCalendar(jc.jewishYear, jc.jewishMonth, 1).apply { inIsrael = place.israel }
        val start = LocalDate.of(first.gregorianYear, first.gregorianMonth + 1, first.gregorianDayOfMonth)
        val days = first.daysInJewishMonth
        val f = HebrewDateFormatter().apply { isHebrewFormat = true; isUseGershGershayim = true }
        val title = f.formatMonth(first) + " " + f.formatHebrewNumber(first.jewishYear % 1000)
        val prev = ui.iconButton("›", "חודש קודם", "c:prev") { move(start.minusDays(1)) }
        val next = ui.iconButton("‹", "חודש הבא", "c:next") { move(start.plusDays(days)) }
        val (frame, c) = ui.page(title, null, { back() }, listOf(prev, next), Triple("זמנים", "4/6 חודש", "חזרה"))
        var focus: View? = null
        for (i in 0 until days) {
            val d = start.plusDays(i)
            val djc = ZmanimCalc.jewishCalendar(d, place.israel)
            val dow = d.dayOfWeek.value % 7
            val parts = ArrayList<String>()
            ZmanimCalc.dayInfo(d, place.israel).takeIf { it.isNotEmpty() }?.let { parts += it }
            if (dow == 6) runCatching { f.formatParsha(djc) }.getOrNull()?.takeIf { it.isNotBlank() }?.let { parts += "פרשת $it" }
            val label = "${f.formatHebrewNumber(i + 1)} · ${DAYS[dow]}"
            val row = ui.row(label, parts.joinToString(" · ").ifEmpty { null }, "${d.dayOfMonth}.${d.monthValue}", "c:$i") {
                act.push(ZmanimPage(act, d))
            }
            if (d == today) { row.isSelected = true; focus = row }
            c.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = ui.dp(2) })
        }
        focus?.let { v -> v.post { v.requestFocus() } }
        return frame
    }

    private fun move(to: LocalDate) { anchor = to; act.rebuild(this) }

    override fun onKey(e: KeyEvent): Boolean {
        val first = e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0
        if (e.keyCode != KeyEvent.KEYCODE_4 && e.keyCode != KeyEvent.KEYCODE_6) return false
        if (first) {
            val place = Place.from(p)
            val a = anchor ?: todayAt(place)
            val jc = ZmanimCalc.jewishCalendar(a, place.israel)
            val d1 = a.minusDays(jc.jewishDayOfMonth - 1)
            move(if (e.keyCode == KeyEvent.KEYCODE_6) d1.plusDays(jc.daysInJewishMonth) else d1.minusDays(1))
        }
        return true
    }

    companion object {
        val DAYS = listOf("א׳", "ב׳", "ג׳", "ד׳", "ה׳", "ו׳", "שבת")
    }
}
