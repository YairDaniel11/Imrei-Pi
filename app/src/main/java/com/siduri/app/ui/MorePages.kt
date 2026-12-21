package com.siduri.app.ui

import android.app.Activity
import android.content.Intent
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import com.siduri.app.MainActivity
import com.siduri.app.data.AutoRule
import com.siduri.app.data.CustomPrayer
import com.siduri.app.data.Reminder
import com.siduri.app.prayer.DayModel
import com.siduri.app.prayer.Prayer
import com.siduri.app.prayer.allPrayers
import com.siduri.app.prayer.findPrayer
import com.siduri.app.reminders.Scheduler
import com.siduri.app.zmanim.Place
import com.siduri.app.zmanim.ZmanKey
import com.siduri.app.zmanim.ZmanimCalc
import com.siduri.app.zmanim.todayAt
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private val DAY_NAMES = listOf("א׳", "ב׳", "ג׳", "ד׳", "ה׳", "ו׳", "ש׳")
private val DAY_FULL = listOf("ראשון", "שני", "שלישי", "רביעי", "חמישי", "שישי", "שבת")

fun daysLabel(days: Set<Int>): String = when {
    days.size == 7 -> "כל יום"
    days == setOf(1, 2, 3, 4, 5, 6) -> "א׳–ו׳"
    days == setOf(1, 2, 3, 4, 5) -> "א׳–ה׳"
    days.isEmpty() -> "אף יום"
    else -> days.sorted().joinToString(" ") { DAY_NAMES[it - 1] }
}

private fun reschedule(act: MainActivity) = Thread { runCatching { Scheduler.rescheduleAll(act) } }.start()

// ====================================================================================
/** Today's zmanim (◀ ▶ or the buttons move a day), and the reminders before them. */
class ZmanimPage(act: MainActivity) : Page(act) {
    private var offset = 0L
    private var playing: Ringtone? = null

    override fun build(): View {
        val place = Place.from(s)
        val date = todayAt(place).plusDays(offset)
        val list = ZmanimCalc.zmanim(date, place)
        val fmt = SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = TimeZone.getTimeZone(place.tz) }
        val now = Date()
        val (frame, col) = ui.page("זמני היום · ${place.name}", null, onBack = { back() })
        with(ui) {
            val nav = horizontal()
            nav.addView(button("‹ אתמול", key = "z:prev") { offset--; act.rebuild(this@ZmanimPage) })
            val mid = vertical().apply { gravity = Gravity.CENTER }
            mid.add(text(ZmanimCalc.hebrewDate(date, place.israel), bodySp, t.text, bold = true).apply { gravity = Gravity.CENTER })
            mid.add(text("${date.dayOfMonth}/${date.monthValue}/${date.year}" + if (offset == 0L) " · היום" else "", subSp, t.sub).apply { gravity = Gravity.CENTER })
            nav.addView(mid, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            nav.addView(button("מחר ›", key = "z:next") { offset++; act.rebuild(this@ZmanimPage) })
            col.add(nav, bottom = 4)
            col.add(text("הזמנים אינם מדויקים ואין לסמוך עליהם בצמצום", subSp, 0xFFC62828.toInt(), bold = true).apply {
                gravity = Gravity.CENTER; setPadding(dp(8), dp(4), dp(8), dp(6))
            })
            list.forEach { z ->
                val past = offset == 0L && z.time.before(now)
                val r = horizontal().apply {
                    background = rounded(t.surface, 10)
                    setPadding(dp(padH), dp(7), dp(padH), dp(7))
                }
                r.addView(text(z.key.label, bodySp, if (past) t.sub else t.text), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                r.addView(text(fmt.format(z.time), bodySp, if (past) t.sub else t.text, bold = true))
                col.add(r, bottom = 2)
            }
            col.add(header("תזכורות"))
            soundRows(col)
            s.reminders.forEach { r ->
                val key = runCatching { ZmanKey.valueOf(r.zman) }.getOrNull()
                col.add(switchRow(key?.label ?: r.zman, r.enabled, sub = "${r.minutesBefore} דקות לפני · אישור לעריכה במקש 5",
                    key = "rem:${r.id}") { on ->
                    if (on) act.ensureNotifications()
                    saveReminders { l -> l.map { if (it.id == r.id) it.copy(enabled = on) else it } }
                }.apply {
                    setOnLongClickListener { editReminder(r); true }
                }, bottom = 3)
            }
            col.add(note("לעריכת תזכורת: לחיצה ארוכה עליה, או מקש 5 כשהיא מסומנת."))
            col.add(button("+ הוספת תזכורת", key = "rem:add") {
                editReminder(Reminder("r" + System.currentTimeMillis(), ZmanKey.SUNSET.name, 15, true))
            }, top = 4)
        }
        return frame
    }

    override fun onKey(e: KeyEvent): Boolean {
        val id = (act.currentFocus?.tag as? String)?.takeIf { it.startsWith("rem:") && it != "rem:add" }?.removePrefix("rem:")
        if (e.keyCode == KeyEvent.KEYCODE_5 && id != null) {
            if (e.action == KeyEvent.ACTION_UP) s.reminders.firstOrNull { it.id == id }?.let { editReminder(it) }
            return true
        }
        return false
    }

    override fun onHidden() { playing?.stop(); playing = null }

    private fun saveReminders(block: (List<Reminder>) -> List<Reminder>) {
        save { it.copy(reminders = block(it.reminders)) }
        reschedule(act)
    }

    private fun editReminder(initial: Reminder) {
        val isNew = s.reminders.none { it.id == initial.id }
        var zman = runCatching { ZmanKey.valueOf(initial.zman) }.getOrDefault(ZmanKey.SUNSET)
        var minutes = initial.minutesBefore
        val keys = ZmanKey.values().toList()
        with(ui) {
            val body = vertical()
            lateinit var zRow: LinearLayout
            lateinit var mRow: LinearLayout
            fun redraw() {
                body.removeAllViews()
                zRow = row("לפני", null, zman.label, "re:zman") {
                    choose("לפני איזה זמן", keys.map { it.label }, keys.indexOf(zman)) { i -> zman = keys[i]; redraw() }
                }
                mRow = stepperRow("דקות לפני", "$minutes",
                    onMinus = { minutes = (minutes - 5).coerceAtLeast(0); redraw(); body.findViewWithTag<View>("st-:דקות לפני")?.requestFocus() },
                    onPlus = { minutes = (minutes + 5).coerceAtMost(180); redraw(); body.findViewWithTag<View>("st+:דקות לפני")?.requestFocus() })
                body.add(zRow, bottom = 3); body.add(mRow)
            }
            redraw()
            dialog(if (isNew) "תזכורת חדשה" else "עריכת תזכורת", body, "שמירה", {
                val nr = initial.copy(zman = zman.name, minutesBefore = minutes, enabled = true)
                act.ensureNotifications()
                saveReminders { l -> if (l.any { it.id == nr.id }) l.map { if (it.id == nr.id) nr else it } else l + nr }
                true
            }, extra = if (isNew) null else "מחיקה" to { saveReminders { l -> l.filterNot { it.id == initial.id } } })
            zRow.post { zRow.requestFocus() }
        }
    }

    /** Sound for all reminders: alarm tone, notification tone, any ringtone on the device, or silent. */
    private fun soundRows(col: LinearLayout) = with(ui) {
        val cur = s.reminderSound
        fun set(v: String) {
            save { it.copy(reminderSound = v) }
            Thread { runCatching { Scheduler.channelFor(act, v) } }.start()
        }
        val custom = cur !in listOf("alarm", "notification", "silent")
        val customName = if (!custom) null else runCatching { RingtoneManager.getRingtone(act, Uri.parse(cur))?.getTitle(act) }.getOrNull() ?: "צליל שנבחר"
        col.add(choiceRow("צליל תזכורת",
            listOf("alarm" to "שעון מעורר", "notification" to "התראה", "silent" to "שקט") + (if (custom) listOf(cur to (customName ?: "")) else emptyList()),
            cur) { set(it) }, bottom = 3)
        val r = horizontal()
        r.addView(button("בחירת צליל…", key = "snd:pick") {
            val i = Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM or RingtoneManager.TYPE_NOTIFICATION or RingtoneManager.TYPE_RINGTONE)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "צליל תזכורת")
                .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, false)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Scheduler.soundUri(cur))
            act.startForResult(i) { code, data ->
                @Suppress("DEPRECATION")
                val uri = data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
                if (code == Activity.RESULT_OK && uri != null) set(uri.toString())
            }
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(4) })
        if (cur != "silent") r.addView(button("השמעה / עצירה", key = "snd:play") {
            if (playing?.isPlaying == true) { playing?.stop(); playing = null } else playing = Scheduler.preview(act, cur)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        col.add(r, bottom = 6)
    }
}

// ====================================================================================
/** Open a prayer directly when the app starts inside a time window. */
class RulesPage(act: MainActivity) : Page(act) {
    override fun build(): View {
        val (frame, col) = ui.page("פתיחה אוטומטית", null, onBack = { back() })
        with(ui) {
            col.add(note("בפתיחת האפליקציה בימים ובשעות שהוגדרו, התפילה תיפתח ישירות במצב התצוגה שנבחר. לעריכה: לחיצה ארוכה או מקש 5."))
            s.rules.forEach { r ->
                val title = findPrayer(s, r.prayerId)?.title ?: r.prayerId
                col.add(switchRow(title, r.enabled, sub = "${daysLabel(r.days)} · ${hm(r.startMin)}–${hm(r.endMin)}" + (r.section?.let { " · $it" } ?: ""),
                    key = "rule:${r.id}") { on -> save { st -> st.copy(rules = st.rules.map { if (it.id == r.id) it.copy(enabled = on) else it }) } }
                    .apply { setOnLongClickListener { editRule(r); true } }, bottom = 3)
            }
            col.add(button("+ הוספת כלל", key = "rule:add") {
                editRule(AutoRule("a" + System.currentTimeMillis(), "svc:shacharit", setOf(1, 2, 3, 4, 5, 6), 6 * 60, 9 * 60))
            }, top = 6)
        }
        return frame
    }

    override fun onKey(e: KeyEvent): Boolean {
        val id = (act.currentFocus?.tag as? String)?.takeIf { it.startsWith("rule:") && it != "rule:add" }?.removePrefix("rule:")
        if (e.keyCode == KeyEvent.KEYCODE_5 && id != null) {
            if (e.action == KeyEvent.ACTION_UP) s.rules.firstOrNull { it.id == id }?.let { editRule(it) }
            return true
        }
        return false
    }

    private fun saveRules(block: (List<AutoRule>) -> List<AutoRule>) = save { it.copy(rules = block(it.rules)) }

    private fun editRule(initial: AutoRule) {
        val isNew = s.rules.none { it.id == initial.id }
        var r = initial
        with(ui) {
            val body = vertical()
            fun redraw(focusTag: String? = null) {
                body.removeAllViews()
                val prayers = allPrayers(s)
                body.add(row("תפילה", null, findPrayer(s, r.prayerId)?.title, "ru:prayer") {
                    choose("בחירת תפילה", prayers.map { it.title }, prayers.indexOfFirst { it.id == r.prayerId }) { i ->
                        if (prayers[i].id != r.prayerId) r = r.copy(prayerId = prayers[i].id, section = null)
                        redraw("ru:prayer")
                    }
                }, bottom = 3)
                body.add(row("פתיחה בקטע", null, r.section ?: "תחילת התפילה", "ru:section") { pickSection(r.prayerId) { sec -> r = r.copy(section = sec); redraw("ru:section") } }, bottom = 3)
                body.add(row("ימים", null, daysLabel(r.days), "ru:days") {
                    chooseMany("ימים", DAY_FULL, r.days.map { it - 1 }.toSet()) { set -> r = r.copy(days = set.map { it + 1 }.toSet()); redraw("ru:days") }
                }, bottom = 3)
                body.add(row("משעה", null, hm(r.startMin), "ru:start") { timePicker("משעה", r.startMin) { m -> r = r.copy(startMin = m); redraw("ru:start") } }, bottom = 3)
                body.add(row("עד שעה", null, hm(r.endMin), "ru:end") { timePicker("עד שעה", r.endMin) { m -> r = r.copy(endMin = m); redraw("ru:end") } }, bottom = 3)
                val themeOptions = listOf<Pair<String?, String>>(null to "כרגיל") + Themes.CHOICES.map { it.first to it.second }
                body.add(choiceRow("ערכת נושא", themeOptions, r.theme) { v -> r = r.copy(theme = v); redraw("ch:ערכת נושא") }, bottom = 3)
                body.add(stepperRow("גודל גופן", r.fontSize?.toString() ?: "כרגיל",
                    onMinus = { r = r.copy(fontSize = r.fontSize?.let { if (it <= 14) null else it - 2 }); redraw("st-:גודל גופן") },
                    onPlus = { r = r.copy(fontSize = ((r.fontSize ?: 20) + 2).coerceAtMost(60)); redraw("st+:גודל גופן") }), bottom = 3)
                body.add(choiceRow("גלילה אוטומטית", listOf<Pair<Boolean?, String>>(null to "כרגיל", true to "פעילה", false to "כבויה"), r.autoScroll) { v ->
                    r = r.copy(autoScroll = v); redraw("ch:גלילה אוטומטית")
                })
                (focusTag?.let { body.findViewWithTag<View>(it) } ?: body.getChildAt(0))?.let { v -> v.post { v.requestFocus() } }
            }
            redraw()
            dialog(if (isNew) "כלל חדש" else "עריכת כלל", body, "שמירה", {
                saveRules { l -> if (l.any { it.id == r.id }) l.map { if (it.id == r.id) r else it } else l + r }
                true
            }, extra = if (isNew) null else "מחיקה" to { saveRules { l -> l.filterNot { it.id == initial.id } } })
        }
    }

    /** Lists the headings of the chosen prayer, as it reads today. */
    private fun pickSection(prayerId: String, onPick: (String?) -> Unit) {
        val p = findPrayer(s, prayerId) ?: return
        val day = DayModel.compute(s)
        val wait = ui.dialog(null, ui.note("טוען את רשימת הקטעים…"))
        act.reader.navFor(openJson(s, readerColors(s, act.theme), p, day.dateFor(p), day.place.israel, false)) { items ->
            wait.dismiss()
            val labels = listOf<CharSequence>("תחילת התפילה") + items.map { it.second }
            ui.choose("פתיחה בקטע", labels, -1) { i ->
                onPick(if (i == 0) null else items[i - 1].first.replace(Regex("[\\u0591-\\u05C7]"), "").trim())
            }
        }
    }
}

// ====================================================================================
/** Order and visibility of the prayers in the main menu. OK picks a row up; ▲▼ move it. */
class HomeOrderPage(act: MainActivity) : Page(act) {
    private var moving: String? = null

    private fun order(): List<Prayer> {
        val all = allPrayers(s)
        val rank = s.homeOrder.withIndex().associate { (i, id) -> id to i }
        return all.withIndex().sortedWith(compareBy({ rank[it.value.id] ?: Int.MAX_VALUE }, { it.index })).map { it.value }
    }

    override fun build(): View {
        val actions = listOf(ui.button("איפוס", key = "ho:reset") {
            ui.confirm("סדר התפריט", "לחזור לסדר האוטומטי ולהציג את כל התפילות?", "איפוס") {
                moving = null
                save { it.copy(homeOrder = emptyList(), homeHidden = emptySet()) }
            }
        })
        val (frame, col) = ui.page("סדר התפריט הראשי", null, onBack = { back() }, actions = actions)
        with(ui) {
            col.add(switchRow("התפילה הנוכחית תמיד ראשונה", s.currentFirst, sub = "לפי זמני היום") { v -> save { it.copy(currentFirst = v) } }, bottom = 6)
            col.add(note(if (moving == null) "אישור על תפילה: הזזה (▲▼, ואישור לסיום). מקש 0 או לחיצה ארוכה: הסתרה או הצגה."
            else "מזיזים את \"${findPrayer(s, moving!!)?.title}\": ▲▼ להזזה, אישור לסיום."))
            val list = order()
            list.forEachIndexed { i, p ->
                val hidden = p.id in s.homeHidden
                val title = (if (p.id == moving) "⇅ " else "") + p.title
                val r = row(title, if (hidden) "מוסתרת בתפריט" else null, "${i + 1}", "ho:${p.id}") {
                    moving = if (moving == p.id) null else p.id
                    act.rebuild(this@HomeOrderPage)
                }
                if (p.id == moving) r.isSelected = true
                r.setOnLongClickListener { toggleHidden(p.id); true }
                col.add(r, bottom = 3)
            }
        }
        return frame
    }

    private fun toggleHidden(id: String) {
        val ids = order().map { it.id }
        save { s -> s.copy(homeHidden = if (id in s.homeHidden) s.homeHidden - id else s.homeHidden + id, homeOrder = ids) }
    }

    private fun move(id: String, d: Int) {
        val ids = order().map { it.id }.toMutableList()
        val i = ids.indexOf(id)
        val j = i + d
        if (i < 0 || j !in ids.indices) return
        ids[i] = ids[j].also { ids[j] = ids[i] }
        save { it.copy(homeOrder = ids) }
    }

    override fun onKey(e: KeyEvent): Boolean {
        val focused = (act.currentFocus?.tag as? String)?.takeIf { it.startsWith("ho:") }?.removePrefix("ho:")
        val m = moving
        if (m != null && (e.keyCode == KeyEvent.KEYCODE_DPAD_UP || e.keyCode == KeyEvent.KEYCODE_DPAD_DOWN)) {
            if (e.action == KeyEvent.ACTION_DOWN) move(m, if (e.keyCode == KeyEvent.KEYCODE_DPAD_UP) -1 else 1)
            return true
        }
        if (e.keyCode == KeyEvent.KEYCODE_0 && focused != null && focused != "reset") {
            if (e.action == KeyEvent.ACTION_UP) toggleHidden(focused)
            return true
        }
        return false
    }

    override fun onBack(): Boolean {
        if (moving != null) { moving = null; act.rebuild(this); return true }
        return false
    }
}

// ====================================================================================
/** The user's own prayers: listed in the main menu and opened in the reader like any other. */
class CustomPrayersPage(act: MainActivity) : Page(act) {
    override fun build(): View {
        val actions = listOf(ui.button("+ חדשה", key = "cp:add") { editPrayer(CustomPrayer("c" + System.currentTimeMillis(), "", "")) })
        val (frame, col) = ui.page("תפילות אישיות", null, onBack = { back() }, actions = actions)
        with(ui) {
            if (s.customPrayers.isEmpty()) {
                col.add(note("אין עדיין תפילות אישיות. בחרו \"+ חדשה\" כדי להוסיף תפילה משלכם; היא תופיע בתפריט הראשי."))
            }
            s.customPrayers.forEach { c ->
                col.add(row(c.title.ifBlank { "ללא שם" }, c.text.lineSequence().firstOrNull { it.isNotBlank() }?.take(40), null, "cp:${c.id}") { editPrayer(c) }, bottom = 3)
            }
        }
        return frame
    }

    private fun saveList(block: (List<CustomPrayer>) -> List<CustomPrayer>) = save { it.copy(customPrayers = block(it.customPrayers)) }

    private fun editPrayer(c: CustomPrayer) {
        val isNew = s.customPrayers.none { it.id == c.id }
        with(ui) {
            val body = vertical()
            val title = edit(c.title, "שם התפילה")
            val text = edit(c.text, "נוסח התפילה", multiline = true)
            body.add(title, bottom = 6)
            body.add(text)
            body.add(note("שורה שמתחילה ב-# היא כותרת (לניווט), שורה שמתחילה ב-> היא הנחיה, ושורה ריקה פותחת פסקה חדשה."))
            dialog(if (isNew) "תפילה חדשה" else "עריכת תפילה", body, "שמירה", {
                if (title.text.isBlank() && text.text.isBlank()) { toast("התפילה ריקה"); false } else {
                    val n = c.copy(title = title.text.toString().trim(), text = text.text.toString())
                    saveList { l -> if (l.any { it.id == n.id }) l.map { if (it.id == n.id) n else it } else l + n }
                    true
                }
            }, extra = if (isNew) null else "מחיקה" to {
                confirm("מחיקת תפילה", "למחוק את \"${c.title.ifBlank { "ללא שם" }}\"?", "מחיקה") { saveList { l -> l.filterNot { it.id == c.id } } }
                Unit
            })
            title.requestFocus()
        }
    }
}
