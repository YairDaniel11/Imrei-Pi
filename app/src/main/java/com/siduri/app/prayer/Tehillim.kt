package com.siduri.app.prayer

import android.content.Context
import com.siduri.app.data.AppSettings
import com.siduri.app.zmanim.ZmanimCalc
import org.json.JSONArray
import com.siduri.app.util.LocalDate

/**
 * Daily Tehillim. Text: Sefaria "Tanach with Ta'amei Hamikra" (public domain), in assets/tehillim.
 * Divisions: the 30 days of the month, the 7 days of the week, the 5 books,
 * or a number of chapters a day counted from a start date (Shabbat and Yom Tov skipped).
 */
object Tehillim {
    const val ID_DAILY = "teh:daily"
    const val ID_ALL = "teh:all"
    const val GROUP = "תהילים"

    /** A run of verses: chapter, first verse, last verse (null = to the end), all 1-based. */
    data class Seg(val ch: Int, val from: Int = 1, val to: Int? = null)

    private fun chs(a: Int, b: Int) = (a..b).map { Seg(it) }

    /** The accepted division by days of the Hebrew month. */
    val MONTH: List<List<Seg>> = listOf(
        chs(1, 9), chs(10, 17), chs(18, 22), chs(23, 28), chs(29, 34), chs(35, 38), chs(39, 43), chs(44, 48),
        chs(49, 54), chs(55, 59), chs(60, 65), chs(66, 68), chs(69, 71), chs(72, 76), chs(77, 78), chs(79, 82),
        chs(83, 87), chs(88, 89), chs(90, 96), chs(97, 103), chs(104, 105), chs(106, 107), chs(108, 112),
        chs(113, 118), listOf(Seg(119, 1, 96)), listOf(Seg(119, 97, 176)), chs(120, 134), chs(135, 139),
        chs(140, 144), chs(145, 150),
    )

    /** By the days of the week, Sunday first. */
    val WEEK: List<List<Seg>> = listOf(chs(1, 29), chs(30, 50), chs(51, 72), chs(73, 89), chs(90, 106), chs(107, 119), chs(120, 150))
    private val WEEK_NAMES = listOf("ראשון", "שני", "שלישי", "רביעי", "חמישי", "שישי", "שבת")

    /** The five books of Tehillim. */
    val BOOKS: List<List<Seg>> = listOf(chs(1, 41), chs(42, 72), chs(73, 89), chs(90, 106), chs(107, 150))
    private val BOOK_NAMES = listOf("ראשון", "שני", "שלישי", "רביעי", "חמישי")

    private var app: Context? = null
    fun init(context: Context) { app = context.applicationContext }

    @Volatile private var cache: List<List<String>>? = null
    fun text(): List<List<String>> = cache ?: synchronized(this) {
        cache ?: run {
            val raw = app!!.assets.open("tehillim/tehillim.json").bufferedReader().use { it.readText() }
            val a = JSONArray(raw)
            (0 until a.length()).map { i -> a.getJSONArray(i).let { v -> (0 until v.length()).map { v.getString(it) } } }
        }.also { cache = it }
    }

    /**
     * Counted days from start up to, not including, date. A day counts when its weekday is in [days]
     * (1 = Sunday … 7 = Shabbat); a Yom Tov on a weekday counts only with [yomTov].
     */
    fun countDays(start: LocalDate, date: LocalDate, israel: Boolean,
                  days: Set<Int> = setOf(1, 2, 3, 4, 5, 6), yomTov: Boolean = false): Int {
        if (!date.isAfter(start)) return 0
        var n = 0
        var d = start
        while (d.isBefore(date)) {
            if (counts(d, israel, days, yomTov)) n++
            d = d.plusDays(1)
        }
        return n
    }

    fun counts(d: LocalDate, israel: Boolean, days: Set<Int>, yomTov: Boolean): Boolean {
        val dow = d.dayOfWeek.value % 7 + 1
        if (dow != 7 && isAssurBemelacha(d, israel)) return yomTov
        return dow in days
    }

    /** Today's portion and a short label for it. */
    fun portion(s: AppSettings, date: LocalDate, israel: Boolean): Pair<String, List<Seg>> {
        val start = if (s.tehillimStart > 0) LocalDate.ofEpochDay(s.tehillimStart) else date
        return when (s.tehillimMode) {
            "week" -> {
                val i = date.dayOfWeek.value % 7  // Sunday = 0
                "יום ${WEEK_NAMES[i]}" to WEEK[i]
            }
            "books" -> {
                val i = countDays(start, date, israel, s.tehillimDays, s.tehillimYomTov) % 5
                "ספר ${BOOK_NAMES[i]}" to BOOKS[i]
            }
            "chapters" -> {
                val n = s.tehillimPerDay.coerceIn(1, 150)
                val first = (countDays(start, date, israel, s.tehillimDays, s.tehillimYomTov).toLong() * n % 150).toInt()
                val list = (0 until n).map { Seg((first + it) % 150 + 1) }
                "פרקים ${hebNum(list.first().ch)}–${hebNum(list.last().ch)}" to list
            }
            else -> {
                val jc = ZmanimCalc.jewishCalendar(date, israel)
                val d = jc.jewishDayOfMonth
                // in a 29-day month the 29th also takes the 30th's portion
                val segs = if (d == 29 && jc.daysInJewishMonth == 29) MONTH[28] + MONTH[29] else MONTH[d - 1]
                "יום ${hebNum(d)} לחודש" to segs
            }
        }
    }

    /** Text in the reader's personal-prayer format: "# heading", then one verse per line. */
    fun customText(segs: List<Seg>): String {
        val t = text()
        val sb = StringBuilder()
        for (seg in segs) {
            val verses = t.getOrNull(seg.ch - 1) ?: continue
            val to = (seg.to ?: verses.size).coerceAtMost(verses.size)
            val head = if (seg.from == 1 && to == verses.size) "פרק ${hebNum(seg.ch)}"
            else "פרק ${hebNum(seg.ch)} (${hebNum(seg.from)}–${hebNum(to)})"
            sb.append("# ").append(head).append('\n')
            for (v in seg.from..to) sb.append(verses[v - 1]).append('\n')
            sb.append('\n')
        }
        return sb.toString()
    }

    fun titleAndText(prayerId: String, s: AppSettings, date: LocalDate, israel: Boolean): Pair<String, String> =
        if (prayerId == ID_ALL) "ספר תהילים" to customText((1..150).map { Seg(it) })
        else portion(s, date, israel).let { (label, segs) -> "תהילים · $label" to customText(segs) }

    fun hebNum(n: Int): String {
        if (n <= 0) return n.toString()
        val sb = StringBuilder()
        var x = n
        val hundreds = listOf(400 to "ת", 300 to "ש", 200 to "ר", 100 to "ק")
        for ((v, l) in hundreds) while (x >= v) { sb.append(l); x -= v }
        when (x) {
            15 -> { sb.append("טו"); x = 0 }
            16 -> { sb.append("טז"); x = 0 }
        }
        val tens = "יכלמנסעפצ"
        if (x >= 10) { sb.append(tens[x / 10 - 1]); x %= 10 }
        if (x > 0) sb.append("אבגדהוזחט"[x - 1])
        return sb.toString()
    }

    val MODES = listOf("month" to "חודשי (30 יום)", "week" to "שבועי", "books" to "חמשת הספרים", "chapters" to "פרקים ליום")
}

