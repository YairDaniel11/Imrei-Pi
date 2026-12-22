package com.siduri.app.ui

import android.view.KeyEvent
import android.view.View
import android.widget.LinearLayout
import com.siduri.app.Catalog
import com.siduri.app.MainActivity
import com.siduri.app.data.Mine
import com.siduri.app.prayer.Tehillim

/** A page of rows under a title bar, with soft keys at the bottom. */
abstract class ListPage(act: MainActivity, private val title: String) : Page(act) {
    open val sub: String? get() = null
    open val keys: Triple<String, String, String> get() = Triple("בחירה", "", "חזרה")
    abstract fun fill(c: LinearLayout)

    override fun build(): View {
        val (frame, content) = ui.page(title, sub, { back() }, keys = keys)
        fill(content)
        return frame
    }

    fun add(c: LinearLayout, v: View) = c.addView(v, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = ui.dp(3) })
}

/** Tehillim: the day's portion, where you stopped, a chapter by number, the five books, קי״ט by letters. */
class TehillimPage(act: MainActivity) : ListPage(act, "תהילים") {
    override fun fill(c: LinearLayout) {
        val day = act.day()
        val today = runCatching { Tehillim.today(day, p.tehillimMode).first }.getOrDefault("")
        add(c, ui.row("תהילים היומי", today, null, "t:today") { act.open("teh:today") })
        add(c, ui.row("המשך מהמקום שעצרת", "פרק ${Tehillim.hebNum(p.tehillimLast)}", null, "t:cont") { act.open("teh:all") })
        add(c, ui.row("פרק לפי מספר", "מקלידים מספר מ-1 עד 150", null, "t:num") {
            ui.input("איזה פרק?", "", "1 עד 150", numeric = true) { s ->
                val n = s.trim().toIntOrNull()
                if (n == null || n !in 1..150) { ui.toast("מספר פרק בין 1 ל-150"); false }
                else { act.open("teh:ch:$n"); true }
            }
        })
        add(c, ui.row("ספר תהילים מההתחלה", null, null, "t:all") { act.open("teh:all", "פרק א") })
        c.addView(ui.header("חמשת הספרים"))
        val names = listOf("ראשון", "שני", "שלישי", "רביעי", "חמישי")
        val ranges = listOf("א–מא", "מב–עב", "עג–פט", "צ–קו", "קז–קנ")
        for (b in 1..5) add(c, ui.row("ספר ${names[b - 1]}", "פרקים ${ranges[b - 1]}", null, "t:b$b") { act.open("teh:book:$b") })
        c.addView(ui.header("פרק קי״ט לפי אותיות"))
        add(c, ui.row("בחירת אות", "לשם, לעילוי נשמה ולרפואה", null, "t:119") {
            val letters = Tehillim.LETTERS.map { it.toString() }
            ui.choose("אות", letters) { i -> act.open("teh:ch:119", "אות ${letters[i]}") }
        })
        c.addView(ui.header("חלוקה יומית"))
        add(c, ui.choiceRow("התהילים היומי", Tehillim.MODES, p.tehillimMode) { p.tehillimMode = it })
    }
}

/** All the other prayers and blessings, by category. */
class MorePage(act: MainActivity) : ListPage(act, "עוד תפילות וברכות") {
    override fun fill(c: LinearLayout) {
        val items = com.siduri.app.Siddur.extras.items
        items.groupBy { it.category }.forEach { (cat, list) ->
            c.addView(ui.header(cat))
            list.forEach { e ->
                val title = e.title.substringBefore(" (")
                val sub = e.title.substringAfter(" (", "").removeSuffix(")").ifEmpty { null }
                add(c, ui.row(title, sub, null, "x:${e.id}") { act.open("x:${e.id}") })
            }
        }
    }
}

/** Prayers the user writes: add, open, change, remove. */
class MinePage(act: MainActivity) : ListPage(act, "התפילות שלי") {
    override val keys get() = Triple("פתיחה", "", "חזרה")
    override fun fill(c: LinearLayout) {
        add(c, ui.row("＋ הוספת תפילה או קטע", "שורה שמתחילה ב-# היא כותרת", null, "mine:add") { edit(null) })
        val all = Mine.all(act)
        if (all.isEmpty()) c.addView(ui.note("עוד לא הוספת תפילות. אפשר להוסיף תפילה לשלום, לפרנסה, לרפואה, או כל קטע שאומרים בקביעות."))
        all.forEach { e ->
            add(c, ui.row(e.title, e.text.lineSequence().firstOrNull { it.isNotBlank() }?.take(60), null, "mine:${e.id}") {
                val acts = listOf("פתיחה", "עריכה", "מחיקה")
                ui.choose(e.title, acts) { i ->
                    when (i) {
                        0 -> act.open("mine:${e.id}")
                        1 -> edit(e)
                        else -> ui.confirm("מחיקה", "למחוק את \"${e.title}\"? אי אפשר לבטל.", "מחיקה") {
                            Mine.remove(act, e.id); act.rebuild(this)
                        }
                    }
                }
            })
        }
    }

    private fun edit(e: Mine.Entry?) {
        ui.input("שם", e?.title ?: "", "למשל: תפילה לפרנסה") { title ->
            if (title.isBlank()) { ui.toast("צריך שם"); false } else {
                ui.input(title.trim(), e?.text ?: "", "הטקסט", multiline = true) { text ->
                    if (text.isBlank()) { ui.toast("צריך טקסט"); false } else {
                        Mine.put(act, Mine.Entry(e?.id ?: Mine.newId(), title.trim(), text.trim()))
                        act.rebuild(this); true
                    }
                }
                true
            }
        }
    }
}

/** Choose what keys 1–9 open on the home page. */
class KeysPage(act: MainActivity) : ListPage(act, "מקשי קיצור") {
    override val sub get() = "מה כל מקש פותח במסך הראשי. 0 פותח תמיד את התפילה של עכשיו."
    override fun fill(c: LinearLayout) {
        val choices = Catalog.choices(act)
        for (d in 1..9) {
            val cur = p.homeKey(d)
            add(c, ui.row("מקש $d", null, cur?.let { Catalog.titleOf(act, it) } ?: "ללא", "key:$d") {
                val opts = listOf<Pair<String?, String>>(null to "ללא") + choices
                ui.choose("מקש $d", opts.map { it.second }, opts.indexOfFirst { it.first == cur }) { i -> p.setHomeKey(d, opts[i].first) }
            })
        }
        add(c, ui.row("חזרה לברירת המחדל", null, null, "key:reset") { p.homeKeys = com.siduri.app.data.Prefs.DEFAULT_KEYS })
    }
}

class AboutPage(act: MainActivity) : ListPage(act, "אודות") {
    override fun fill(c: LinearLayout) {
        val v = runCatching { act.packageManager.getPackageInfo(act.packageName, 0).versionName }.getOrDefault("")
        c.addView(ui.text("אמרי פי $v", ui.titleSp, ui.t.text, bold = true).apply { setPadding(ui.dp(ui.padH), ui.dp(8), ui.dp(ui.padH), ui.dp(4)) })
        c.addView(ui.note("סידור לאנדרואיד, גם לטלפונים עם מקשים ולאנדרואיד 4.4. עובד בלי אינטרנט."))
        c.addView(ui.header("מקשים בתפילה"))
        c.addView(ui.note("▲▼ גלילה · 2/8 דף · 4/6 קטע קודם והבא · 5 רשימת הקטעים · * # גודל אותיות · 0 גלילה אוטומטית · 1 לתחילה · חזרה יוצא"))
        c.addView(ui.header("מקורות"))
        c.addView(ui.note("נוסחי התפילה וכללי ההוספות לפי הימים: תוסף \"סידורון\" לאוצריא (Y-PLONI/siduron_plugin)."))
        c.addView(ui.note("תהילים: Sefaria, תנ\"ך עם טעמי המקרא (נחלת הכלל)."))
        c.addView(ui.note("טעמי המקרא בפסוקי התפילות: \"מקרא על פי המסורה\", ויקיטקסט, דרך Sefaria, ברישיון CC BY-SA. הרעיון ומפת פסוקי דזמרה: תוסף סידורון."))
        c.addView(ui.note("זמני היום: KosherJava Zmanim (LGPL)."))
        c.addView(ui.note("גופנים: David Libre, Frank Ruhl Libre, Noto Serif Hebrew, Alef, Ezra SIL, ברישיון SIL OFL."))
    }
}
