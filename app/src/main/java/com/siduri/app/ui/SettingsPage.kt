package com.siduri.app.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.TypefaceSpan
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.siduri.app.BuildConfig
import com.siduri.app.MainActivity
import com.siduri.app.data.AppSettings
import com.siduri.app.prayer.Tehillim
import com.siduri.app.prayer.allPrayers
import com.siduri.app.reminders.Scheduler
import com.siduri.app.util.LocalDate
import com.siduri.app.zmanim.Cities
import com.siduri.app.zmanim.Place
import java.io.File
import java.util.TimeZone

val VOLUME_KEYS = listOf("page" to "דפדוף", "speed" to "מהירות הגלילה", "lines" to "גלילה בשורות", "off" to "עוצמת קול רגילה")

val TEXT_COLORS = listOf(
    0 to "לפי ערכת הנושא",
    0xFF000000.toInt() to "שחור", 0xFF1B1B1B.toInt() to "פחם", 0xFF3B2A14.toInt() to "חום כהה", 0xFF0D2A4A.toInt() to "כחול כהה",
    0xFFFFFFFF.toInt() to "לבן", 0xFFE8E6E3.toInt() to "אפור בהיר", 0xFFF3E5C0.toInt() to "שמנת", 0xFFFFD27A.toInt() to "זהוב",
)
val INSTR_COLORS = listOf(
    0 to "לפי ערכת הנושא",
    0xFF6B5B3E.toInt() to "חום", 0xFF8A5A00.toInt() to "זהב", 0xFF9E2B25.toInt() to "אדום", 0xFF1F5F8B.toInt() to "כחול",
    0xFF2E7D32.toInt() to "ירוק", 0xFF757575.toInt() to "אפור", 0xFFB3A48A.toInt() to "בז׳", 0xFF7FB3D5.toInt() to "תכלת",
)

fun fontLabel(s: AppSettings): String = when {
    s.fontFile.isNotBlank() -> File(s.fontFile).nameWithoutExtension
    s.fontFamily.isBlank() -> "גופן המערכת"
    else -> BUNDLED_FONTS.firstOrNull { it.family == s.fontFamily }?.label ?: s.fontFamily
}

/** A color name with a colored square in front of it. */
private fun swatch(color: Int, label: String): CharSequence {
    if (color == 0) return label
    return SpannableStringBuilder("■■ ").apply {
        setSpan(ForegroundColorSpan(color), 0, 2, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        append(label)
    }
}

/** Settings: a list of sections, each on its own page (easier with the keypad than tabs). */
class SettingsPage(act: MainActivity) : Page(act) {
    override fun build(): View {
        val (frame, col) = ui.page("הגדרות", null, onBack = { back() })
        with(ui) {
            SECTIONS.forEachIndexed { i, (title, sub) ->
                col.add(row(title, sub, "${i + 1}", "sec:$i") { act.push(SettingsSection(act, i)) }, bottom = 3)
            }
        }
        return frame
    }

    override fun onKey(e: android.view.KeyEvent): Boolean {
        val d = e.keyCode - android.view.KeyEvent.KEYCODE_1
        if (d in SECTIONS.indices) {
            if (e.action == android.view.KeyEvent.ACTION_UP) act.push(SettingsSection(act, d))
            return true
        }
        return false
    }

    companion object {
        val SECTIONS = listOf(
            "תצוגה וערכות נושא" to "ערכת נושא, גופן, צבעים, מסך מלא",
            "תוכן התפילה" to "נוסח, מניין, גלילה אוטומטית",
            "שמירת ערנות" to "רטט כשאין תזוזה",
            "תפריט ראשי" to "סדר התפילות ותפילות אישיות",
            "מקשים" to "דפדוף, גלילה ומקשי המספרים",
            "מיקום וזמנים" to "עיר, תזכורות ופתיחה אוטומטית",
            "תהילים" to "חלוקה ותזכורת",
            "אודות וחיבור לעוזר" to "גרסה, מקורות ופקודות קוליות",
        )
    }
}

class SettingsSection(act: MainActivity, private val tab: Int) : Page(act) {
    private var preview = true

    override fun build(): View {
        val (frame, col) = ui.page(SettingsPage.SECTIONS[tab].first, null, onBack = { back() })
        if (tab <= 1 && preview) {
            // the shared reader shows a sample with the current display settings; it takes no focus
            val box = FrameLayout(act).apply { setPadding(ui.dp(6), ui.dp(4), ui.dp(6), ui.dp(4)) }
            act.reader.detach()
            act.reader.view.isFocusable = false
            box.addView(act.reader.view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(if (ui.small) 96 else 120)))
            frame.addView(box, 2, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            showSample()
        }
        when (tab) {
            0 -> display(col)
            1 -> content(col)
            2 -> alert(col)
            3 -> menu(col)
            4 -> keys(col)
            5 -> place(col)
            6 -> tehillim(col)
            else -> about(col)
        }
        return frame
    }

    private fun showSample() {
        val c = readerColors(s, act.themeFor(s))
        act.reader.view.setBackgroundColor(c.bg)
        act.reader.setDisplay(displayJson(s, c))
        act.reader.showSample(SAMPLE_HTML)
    }

    override fun onHidden() {
        act.reader.view.isFocusable = true
        act.reader.detach()
    }

    private fun refreshSchedules() = Thread { runCatching { Scheduler.rescheduleAll(act) } }.start()

    // ---------- תצוגה ----------

    private fun display(col: LinearLayout) = with(ui) {
        col.rows(
            choiceRow("ערכת נושא", Themes.CHOICES, s.theme, sub = "צבעי התפילה והתפריטים") { v -> save { it.copy(theme = v) } },
            choiceRow("צבע הממשק", UI_PALETTES.map { it.id to it.label }, s.uiColor.takeIf { c -> UI_PALETTES.any { it.id == c } } ?: "gold",
                sub = "כפתורים, הדגשות וטבעת הבחירה") { v -> save { it.copy(uiColor = v) } },
            stepperRow("גודל גופן", "${s.fontSize}",
                onMinus = { save { it.copy(fontSize = (it.fontSize - 1).coerceAtLeast(12)) } },
                onPlus = { save { it.copy(fontSize = (it.fontSize + 1).coerceAtMost(60)) } }),
            row("גופן", null, fontLabel(s), "set:font") { fontPicker() },
            row("צבע הטקסט", null, TEXT_COLORS.firstOrNull { it.first == s.textColor }?.second ?: "מותאם", "set:tc") {
                choose("צבע הטקסט", TEXT_COLORS.map { swatch(it.first, it.second) }, TEXT_COLORS.indexOfFirst { it.first == s.textColor }) { i ->
                    save { it.copy(textColor = TEXT_COLORS[i].first) }
                }
            },
            row("צבע הנחיות והערות", null, INSTR_COLORS.firstOrNull { it.first == s.instrColor }?.second ?: "מותאם", "set:ic") {
                choose("צבע הנחיות והערות", INSTR_COLORS.map { swatch(it.first, it.second) }, INSTR_COLORS.indexOfFirst { it.first == s.instrColor }) { i ->
                    save { it.copy(instrColor = INSTR_COLORS[i].first) }
                }
            },
            stepperRow("ריווח שורות", String.format(java.util.Locale.US, "%.1f", s.lineHeight),
                onMinus = { save { it.copy(lineHeight = ((it.lineHeight * 10 + 0.5f).toInt() - 1).coerceAtLeast(10) / 10f) } },
                onPlus = { save { it.copy(lineHeight = ((it.lineHeight * 10 + 0.5f).toInt() + 1).coerceAtMost(30) / 10f) } }),
            stepperRow("שוליים", "${s.margin}",
                onMinus = { save { it.copy(margin = (it.margin - 2).coerceAtLeast(0)) } },
                onPlus = { save { it.copy(margin = (it.margin + 2).coerceAtMost(40)) } }),
            choiceRow("יישור", listOf("right" to "לימין", "justify" to "לשני הצדדים"), s.align) { v -> save { it.copy(align = v) } },
            switchRow("ניקוד", s.nikud) { v -> save { it.copy(nikud = v) } },
            switchRow("טעמי המקרא", s.teamim && s.nikud, sub = "בפסוקים שיש בהם טעמים") { v -> save { it.copy(teamim = v) } },
            choiceRow("הצגת שם ה׳", listOf("yy" to "יְיָ", "yedovid" to "יְדֹוָד", "hashem" to "ה׳", "source" to "ככתוב"), s.divineName) { v ->
                save { it.copy(divineName = v) }
            },
            switchRow("מסך מלא בתפילה", s.fullScreen, sub = "הסתרת שורת המצב") { v -> save { it.copy(fullScreen = v) } },
            switchRow("השארת המסך דלוק בתפילה", s.keepScreenOn) { v -> save { it.copy(keepScreenOn = v) } },
            switchRow("שעון בפינה במסך מלא", s.clock) { v -> save { it.copy(clock = v) } },
            switchRow("תצוגה מקדימה למעלה", preview) { v -> preview = v; act.rebuild(this@SettingsSection) },
        )
    }

    // ---------- תוכן ----------

    private fun content(col: LinearLayout) = with(ui) {
        col.rows(
            choiceRow("נוסח", listOf("ashkenaz" to "אשכנז", "sfard" to "ספרד", "edot_mizrach" to "עדות המזרח"), s.nusach) { v -> save { it.copy(nusach = v) } },
            choiceRow("תפילה", listOf(true to "עם מניין", false to "ביחידות"), s.withMinyan) { v -> save { it.copy(withMinyan = v) } },
            choiceRow("נוסח המתפלל", listOf("male" to "איש", "female" to "אישה"), s.gender) { v -> save { it.copy(gender = v) } },
            choiceRow("פורים", listOf("fourteenth" to "י״ד", "fifteenth" to "ט״ו (מוקפות)", "both" to "שניהם"), s.purimDate) { v -> save { it.copy(purimDate = v) } },
            switchRow("גלילה אוטומטית בפתיחת תפילה", s.autoScroll) { v -> save { it.copy(autoScroll = v) } },
            stepperRow("מהירות גלילה", "${s.scrollSpeed}",
                onMinus = { save { it.copy(scrollSpeed = (it.scrollSpeed - 1).coerceAtLeast(1)) } },
                onPlus = { save { it.copy(scrollSpeed = (it.scrollSpeed + 1).coerceAtMost(10)) } }),
        )
    }

    // ---------- שמירת ערנות ----------

    private fun alert(col: LinearLayout) = with(ui) {
        col.rows(
            switchRow("רטט כשאין תזוזה", s.alert, sub = "אם לא גללת זמן מה (או שהגלילה האוטומטית הגיעה לסוף), הטלפון ירטוט עד שתזיז. אפשר גם להפעיל מהסרגל בתפילה.") { v ->
                save { it.copy(alert = v) }
            },
            choiceRow("באילו תפילות", listOf(true to "בכולן", false to "בתפילות נבחרות"), s.alertAll) { v -> save { it.copy(alertAll = v) } },
        )
        if (!s.alertAll) {
            val all = allPrayers(s)
            col.rows(row("בחירת תפילות", null, if (s.alertPrayers.isEmpty()) "לא נבחרו" else "${s.alertPrayers.size}", "set:alertpick") {
                chooseMany("שמירת ערנות בתפילות", all.map { it.title }, all.indices.filter { all[it].id in s.alertPrayers }.toSet()) { set ->
                    save { it.copy(alertPrayers = set.map { i -> all[i].id }.toSet()) }
                }
            })
        }
        col.rows(
            stepperRow("אחרי כמה דקות", "${s.alertMinutes}",
                onMinus = { save { it.copy(alertMinutes = (it.alertMinutes - 1).coerceAtLeast(1)) } },
                onPlus = { save { it.copy(alertMinutes = (it.alertMinutes + 1).coerceAtMost(30)) } }),
            stepperRow("משך הרטט (שניות)", "${s.alertSeconds}", sub = "נעצר מיד כשמזיזים",
                onMinus = { save { it.copy(alertSeconds = (it.alertSeconds - 1).coerceAtLeast(1)) } },
                onPlus = { save { it.copy(alertSeconds = (it.alertSeconds + 1).coerceAtMost(60)) } }),
        )
    }

    // ---------- תפריט ראשי ----------

    private fun menu(col: LinearLayout) = with(ui) {
        col.rows(
            row("סדר התפילות בתפריט", null, if (s.homeOrder.isEmpty() && s.homeHidden.isEmpty()) "אוטומטי" else "מותאם", "set:order") {
                act.push(HomeOrderPage(act))
            },
            row("תפילות אישיות", null, "${s.customPrayers.size}", "set:custom") { act.push(CustomPrayersPage(act)) },
        )
    }

    // ---------- מקשים ----------

    private fun keys(col: LinearLayout) = with(ui) {
        col.rows(
            choiceRow("מקשי עוצמת הקול בתפילה", VOLUME_KEYS, s.volumeKeys) { v -> save { it.copy(volumeKeys = v) } },
            switchRow("דפדוף בהקשה למעלה ולמטה", s.tapPaging, sub = "במסך מגע. כשכבוי, הקשה בכל מקום פותחת את הסרגל") { v -> save { it.copy(tapPaging = v) } },
            stepperRow("שורות בכל לחיצה", "${s.keyScrollLines}", sub = "חץ למעלה/למטה",
                onMinus = { save { it.copy(keyScrollLines = (it.keyScrollLines - 1).coerceAtLeast(1)) } },
                onPlus = { save { it.copy(keyScrollLines = (it.keyScrollLines + 1).coerceAtMost(30)) } }),
            switchRow("מקשי המספרים לגלילה", s.digitSpeedKeys, sub = "1–9 מפעיל גלילה במהירות זו, 0 עוצר") { v -> save { it.copy(digitSpeedKeys = v) } },
        )
        col.add(header("בתפילה"))
        val lines = mutableListOf(
            "◀ ▶ (חצים לצדדים): דף הבא / קודם",
            "▲ ▼ (חצים למעלה/למטה): ${s.keyScrollLines} שורות",
            "אישור / תפריט: סרגל הכלים (הכול נגיש בחצים)",
            "✱: הפעלה או עצירה של גלילה אוטומטית",
            "#: כותרת הבאה · לחיצה ארוכה: כותרת קודמת",
            if (s.digitSpeedKeys) "1–9: גלילה במהירות המספר · 0: עצירה" else "2/8: כותרת קודמת/הבאה · 4/6: דף הבא/קודם",
        )
        when (s.volumeKeys) {
            "page" -> lines += "עוצמת קול: דף הבא / קודם"
            "speed" -> lines += "עוצמת קול: גלילה אוטומטית מהירה / איטית יותר"
            "lines" -> lines += "עוצמת קול: ${s.keyScrollLines} שורות למטה / למעלה"
        }
        lines += if (s.tapPaging) "במסך מגע: הקשה למעלה/למטה מדפדפת, באמצע פותחת את הסרגל" else "במסך מגע: הקשה פותחת את הסרגל"
        lines += "צביטה בשתי אצבעות: הגדלה והקטנה של הגופן"
        col.add(note(lines.joinToString("\n")))
        col.add(header("בתפריטים"))
        col.add(note("חצים לתנועה, אישור לבחירה, חזרה ליציאה.\nבמסך הראשי ובהגדרות: 1–9 פותחים את הפריט במספר הזה."))
    }

    // ---------- מיקום וזמנים ----------

    private fun place(col: LinearLayout) = with(ui) {
        col.rows(
            row("עיר", null, Place.from(s).name, "set:city") {
                choose("בחירת עיר", Cities.all.map { it.name }, Cities.all.indexOfFirst { it.id == s.cityId }) { i ->
                    save { it.copy(cityId = Cities.all[i].id) }
                    refreshSchedules()
                }
            },
            row("מיקום נוכחי (GPS)", "לחישוב זמנים מדויק לפי המכשיר", null, "set:gps") {
                act.withPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION) { ok ->
                    if (ok) locate(act) { loc -> save { it.withLocation(loc) }; refreshSchedules() }
                    else toast("אין הרשאת מיקום")
                }
            },
            row("זמני היום ותזכורות", null, null, "set:zmanim") { act.push(ZmanimPage(act)) },
            row("פתיחה אוטומטית לפי זמנים", null, "${s.rules.count { it.enabled }} פעילים", "set:rules") { act.push(RulesPage(act)) },
        )
    }

    // ---------- תהילים ----------

    private fun tehillim(col: LinearLayout) = with(ui) {
        val today = LocalDate.now()
        val israel = Place.from(s).israel
        val portion = runCatching { Tehillim.portion(s, today, israel).first }.getOrDefault("")
        fun saveT(block: (AppSettings) -> AppSettings) { save(block); refreshSchedules() }
        col.rows(choiceRow("חלוקה", Tehillim.MODES, s.tehillimMode) { v ->
            // books and chapters count from today when chosen
            saveT { it.copy(tehillimMode = v, tehillimStart = if (v == "books" || v == "chapters") today.toEpochDay() else it.tehillimStart) }
        })
        if (s.tehillimMode == "chapters") {
            col.rows(stepperRow("פרקים בכל יום", "${s.tehillimPerDay}",
                onMinus = { saveT { it.copy(tehillimPerDay = (it.tehillimPerDay - 1).coerceAtLeast(1)) } },
                onPlus = { saveT { it.copy(tehillimPerDay = (it.tehillimPerDay + 1).coerceAtMost(150)) } }))
        }
        if (s.tehillimMode == "chapters" || s.tehillimMode == "books") {
            val names = listOf("ראשון", "שני", "שלישי", "רביעי", "חמישי", "שישי", "שבת")
            col.rows(
                row("ימים שבהם אומרים", null, s.tehillimDays.sorted().joinToString(" ") { names[it - 1].take(1) + "׳" }, "set:tdays") {
                    chooseMany("ימים שבהם אומרים", names, s.tehillimDays.map { it - 1 }.toSet()) { set ->
                        if (set.isNotEmpty()) saveT { it.copy(tehillimDays = set.map { i -> i + 1 }.toSet()) }
                    }
                },
                switchRow("גם ביום טוב", s.tehillimYomTov, sub = "יום טוב שחל בימי החול") { v -> saveT { it.copy(tehillimYomTov = v) } },
                row("להתחיל מחדש מהיום", "רק הימים שנבחרו נספרים", null, "set:trestart") { saveT { it.copy(tehillimStart = today.toEpochDay()) } },
            )
        }
        col.add(note("היום: $portion"))
        col.rows(switchRow("תזכורת לתהילים היומי", s.tehillimReminder, sub = "לא בשבת וביום טוב. הצליל לפי ההגדרה במסך הזמנים") { v ->
            if (v) act.ensureNotifications()
            saveT { it.copy(tehillimReminder = v) }
        })
        if (s.tehillimReminder) {
            col.rows(row("שעת התזכורת", null, hm(s.tehillimReminderMin), "set:ttime") {
                timePicker("שעת התזכורת", s.tehillimReminderMin) { m -> saveT { it.copy(tehillimReminderMin = m) } }
            })
        }
    }

    // ---------- אודות ----------

    private fun about(col: LinearLayout) = with(ui) {
        col.add(text("אמרי פי · גרסה ${BuildConfig.VERSION_NAME}", titleSp, t.text, bold = true).apply { setPadding(dp(padH), dp(8), dp(padH), dp(4)) })
        col.add(note("טקסטי התפילה והמנוע: פרויקט אוצריא\n(סידורון, smart-siddur, hebcal, KosherJava, תהילים מספריא, גופנים מ־Google Fonts, Culmus ו־SIL)"))
        col.add(header("חיבור לעוזר אישי"))
        col.add(note(
            "כשהאפליקציה \"עוזר אישי\" מותקנת, אפשר לבקש ממנה בקול או בהקלדה:\n" +
                "• \"פתח לי את תפילת ערבית\", \"תפילת מנחה\" – פותח את התפילה.\n" +
                "• \"עלינו לשבח\" – פותח את הקטע בתפילה של עכשיו לפי זמני היום (אחרי השקיעה: בערבית).\n" +
                "• \"שיר של יום\" – פותח את שיר של יום של היום, גם כשעכשיו לא זמן שחרית.\n" +
                "• \"אשרי של מנחה\" – קטע מתפילה מסוימת.\n" +
                "• \"ברכת המזון\", \"תפילת הדרך\" – תפילות נוספות."
        ))
    }

    // ---------- גופן ----------

    private fun fontPicker() {
        val sample = "שָׁלוֹם עֲלֵיכֶם"
        val items = ArrayList<CharSequence>()
        val actions = ArrayList<() -> Unit>()
        var selected = -1
        fun add(label: String, tf: Typeface?, isSel: Boolean, a: () -> Unit) {
            if (isSel) selected = items.size
            items += SpannableStringBuilder("$label\n").apply {
                val st = length
                append(sample)
                if (tf != null) setSpan(TypefaceSpanCompat(tf), st, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            actions += a
        }
        add("גופן המערכת", null, s.fontFamily.isBlank() && s.fontFile.isBlank()) { save { it.copy(fontFamily = "", fontFile = "") } }
        BUNDLED_FONTS.forEach { f ->
            add("${f.label} · ${f.category}", assetFont(f.file), s.fontFile.isBlank() && s.fontFamily == f.family) {
                save { it.copy(fontFamily = f.family, fontFile = "") }
            }
        }
        (File(act.filesDir, "fonts").listFiles()?.sortedBy { it.name } ?: emptyList()).forEach { f ->
            add("${f.nameWithoutExtension} · נטען", fileFont(f.path), s.fontFile == f.path) { save { it.copy(fontFile = f.path) } }
        }
        systemFonts().forEach { f ->
            add("${f.nameWithoutExtension} · מערכת", fileFont(f.path), s.fontFile == f.path) { save { it.copy(fontFile = f.path) } }
        }
        items += "+ טעינת קובץ גופן (TTF/OTF)"
        actions += { importFontFile() }
        ui.choose("גופן", items, selected) { i -> actions[i]() }
    }

    private fun importFontFile() {
        val i = Intent(Intent.ACTION_GET_CONTENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE)
        act.startForResult(Intent.createChooser(i, "קובץ גופן")) { code, data ->
            val uri = data?.data
            if (code == android.app.Activity.RESULT_OK && uri != null) {
                val f = importFont(act, uri)
                if (f != null) save { it.copy(fontFile = f.path) } else ui.toast("לא ניתן לטעון את הקובץ")
            }
        }
    }

    private val typefaces = HashMap<String, Typeface?>()
    private fun assetFont(file: String): Typeface? = typefaces.getOrPut(file) {
        runCatching { Typeface.createFromAsset(act.assets, "siddur/fonts/$file") }.getOrNull()
    }
    private fun fileFont(path: String): Typeface? = typefaces.getOrPut(path) { runCatching { Typeface.createFromFile(path) }.getOrNull() }

    private fun systemFonts(): List<File> =
        listOf(File("/system/fonts"), File("/product/fonts"))
            .flatMap { it.listFiles()?.toList() ?: emptyList() }
            .filter { it.isFile && (it.name.endsWith(".ttf", true) || it.name.endsWith(".otf", true)) }
            .filter { it.name.contains("Hebrew", true) || it.name.contains("Heb", true) }
            .sortedBy { it.name }
}

/** TypefaceSpan(Typeface) exists only from Android 9; this works everywhere. */
class TypefaceSpanCompat(private val tf: Typeface) : android.text.style.MetricAffectingSpan() {
    override fun updateDrawState(p: android.text.TextPaint) { p.typeface = tf }
    override fun updateMeasureState(p: android.text.TextPaint) { p.typeface = tf }
}

fun hm(min: Int) = String.format(java.util.Locale.US, "%02d:%02d", min / 60, min % 60)

/** Copies a font the user picked into the app's files so it stays available. */
fun importFont(context: Context, uri: Uri): File? = runCatching {
    var name = "font.ttf"
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) name = c.getString(0) ?: name
    }
    name = name.replace(Regex("[^\\w.\\-א-ת ]"), "_")
    if (!name.endsWith(".ttf", true) && !name.endsWith(".otf", true)) name += ".ttf"
    val dir = File(context.filesDir, "fonts").apply { mkdirs() }
    val out = File(dir, name)
    context.contentResolver.openInputStream(uri)!!.use { input -> out.outputStream().use { input.copyTo(it) } }
    Typeface.createFromFile(out)  // throws if it is not a font
    out
}.getOrNull()

fun AppSettings.withLocation(l: Location) = copy(
    cityId = "gps", gpsLat = l.latitude, gpsLon = l.longitude,
    gpsElevation = if (l.hasAltitude()) l.altitude else 0.0, gpsTz = TimeZone.getDefault().id,
)

@SuppressLint("MissingPermission")
@Suppress("DEPRECATION")
fun locate(context: Context, onLocation: (Location) -> Unit) {
    fun toast(s: String) = android.widget.Toast.makeText(context, s, android.widget.Toast.LENGTH_SHORT).show()
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    val last = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.PASSIVE_PROVIDER)
        .mapNotNull { p -> runCatching { lm.getLastKnownLocation(p) }.getOrNull() }
        .maxByOrNull { it.time }
    if (last != null && System.currentTimeMillis() - last.time < 6 * 3600_000L) {
        onLocation(last); toast("המיקום עודכן"); return
    }
    val provider = when {
        runCatching { lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false) -> LocationManager.NETWORK_PROVIDER
        runCatching { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false) -> LocationManager.GPS_PROVIDER
        else -> null
    }
    if (provider == null) {
        if (last != null) onLocation(last)
        toast(if (last != null) "נעשה שימוש במיקום האחרון הידוע" else "שירותי המיקום כבויים")
        return
    }
    toast("מאתר מיקום…")
    val listener = object : LocationListener {
        override fun onLocationChanged(loc: Location) { onLocation(loc); toast("המיקום עודכן") }
        override fun onStatusChanged(p: String?, s: Int, e: Bundle?) {}
        override fun onProviderEnabled(p: String) {}
        override fun onProviderDisabled(p: String) {}
    }
    runCatching { lm.requestSingleUpdate(provider, listener, android.os.Looper.getMainLooper()) }
        .onFailure { if (last != null) onLocation(last) else toast("לא ניתן לאתר מיקום") }
}
