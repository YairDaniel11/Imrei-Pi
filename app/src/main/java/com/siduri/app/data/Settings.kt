package com.siduri.app.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/** Everything the user can set. Colors are ARGB ints; 0 means "theme default". */
data class AppSettings(
    // תצוגה
    val theme: String = "light",           // a Themes id: light | white | sepia | dark | black | night | green | contrast | sun | system
    val fontSize: Int = 22,
    val fontFamily: String = "Frank Ruhl Libre",
    val textColor: Int = 0,
    val instrColor: Int = 0,
    val lineHeight: Float = 1.5f,
    val align: String = "right",           // right | justify
    val nikud: Boolean = true,
    val teamim: Boolean = true,
    val divineName: String = "yy",         // yy | yedovid | hashem | source
    val margin: Int = 6,
    val fontFile: String = "",            // a font file from the device (absolute path); overrides fontFamily
    val keepScreenOn: Boolean = true,
    val fullScreen: Boolean = true,
    val dynamicColor: Boolean = false,     // legacy; replaced by uiColor = "system"
    val uiColor: String = "gold",          // interface colors: a preset name, or "system" (Material You)
    val clock: Boolean = true,             // small clock in the corner in full screen
    val reminderSound: String = "alarm",   // alarm | notification | silent | a ringtone URI
    // שמירת ערנות: vibrate when the reader has not moved for a while
    val alert: Boolean = false,
    val alertMinutes: Int = 3,
    val alertSeconds: Int = 5,
    val alertAll: Boolean = true,              // false: only the prayers in alertPrayers
    val alertPrayers: Set<String> = emptySet(),
    // תהילים יומי
    val tehillimMode: String = "month",    // month | week | books | chapters
    val tehillimPerDay: Int = 5,           // for "chapters"
    val tehillimDays: Set<Int> = setOf(1, 2, 3, 4, 5, 6),  // days counted in books/chapters: 1 = Sunday … 7 = Shabbat
    val tehillimYomTov: Boolean = false,   // count Yom Tov days (on a weekday) too
    val tehillimStart: Long = 0,           // epoch day the books/chapters cycle starts (0 = not set)
    val tehillimReminder: Boolean = false,
    val tehillimReminderMin: Int = 20 * 60,
    // מקשים
    val volumeKeysPage: Boolean = true,    // legacy; replaced by volumeKeys
    val volumeKeys: String = "page",       // what the volume keys do in a prayer: page | speed | lines | off
    val tapPaging: Boolean = true,         // touch: a tap at the top / bottom of the page turns it
    val keyScrollLines: Int = 3,           // lines per D-pad up/down press
    val digitSpeedKeys: Boolean = true,    // 1-9 = autoscroll speed, 0 = stop
    // תוכן
    val nusach: String = "edot_mizrach",   // edot_mizrach | sfard | ashkenaz
    val withMinyan: Boolean = true,
    val gender: String = "male",           // male | female: wording in ברכות השחר, מודה אני etc.
    val purimDate: String = "fourteenth",  // fourteenth | fifteenth (Shushan Purim, walled cities) | both
    val autoScroll: Boolean = false,
    val scrollSpeed: Int = 3,              // 1..10
    // מיקום
    val cityId: String = "jerusalem",      // a City id, or "gps"
    val gpsLat: Double = 31.778,
    val gpsLon: Double = 35.235,
    val gpsElevation: Double = 0.0,
    val gpsTz: String = "Asia/Jerusalem",
    // תזכורות ופתיחה אוטומטית
    val reminders: List<Reminder> = Reminder.defaults(),
    val rules: List<AutoRule> = emptyList(),
    // תפריט ראשי
    val homeOrder: List<String> = emptyList(),   // prayer ids; empty = automatic order
    val homeHidden: Set<String> = emptySet(),
    val currentFirst: Boolean = true,
    val customPrayers: List<CustomPrayer> = emptyList(),
)

/** A prayer the user typed in. "# " lines are headings, "> " lines are instructions. */
data class CustomPrayer(val id: String, val title: String, val text: String) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("title", title).put("text", text)

    companion object {
        fun fromJson(o: JSONObject) = CustomPrayer(o.getString("id"), o.optString("title"), o.optString("text"))
    }
}

data class Reminder(
    val id: String,
    val zman: String,          // a ZmanKey name
    val minutesBefore: Int,
    val enabled: Boolean,
) {
    fun toJson() = JSONObject().put("id", id).put("zman", zman).put("min", minutesBefore).put("on", enabled)

    companion object {
        fun fromJson(o: JSONObject) = Reminder(
            o.getString("id"), o.getString("zman"), o.optInt("min", 10), o.optBoolean("on", true),
        )
        fun defaults() = listOf(
            Reminder("r1", "SOF_SHMA_GRA", 15, false),
            Reminder("r2", "SOF_TFILA_GRA", 15, false),
            Reminder("r3", "SUNSET", 20, false),
        )
    }
}

/**
 * Open a prayer directly when the app is launched inside a time window.
 * days: 1 = Sunday … 7 = Saturday. Times are minutes after midnight; end < start wraps midnight.
 * Overrides are null when the rule keeps the regular setting.
 */
data class AutoRule(
    val id: String,
    val prayerId: String,
    val days: Set<Int>,
    val startMin: Int,
    val endMin: Int,
    val enabled: Boolean = true,
    val theme: String? = null,
    val fontSize: Int? = null,
    val autoScroll: Boolean? = null,
    val section: String? = null,           // open at this heading (by name)
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("prayer", prayerId).put("days", JSONArray(days.sorted()))
        .put("start", startMin).put("end", endMin).put("on", enabled)
        .put("theme", theme ?: JSONObject.NULL)
        .put("fontSize", fontSize ?: JSONObject.NULL)
        .put("auto", autoScroll ?: JSONObject.NULL)
        .put("section", section ?: JSONObject.NULL)

    fun matches(dayOfWeek: Int, minuteOfDay: Int): Boolean {
        if (!enabled) return false
        return if (startMin <= endMin) {
            dayOfWeek in days && minuteOfDay in startMin until endMin
        } else {
            // wraps midnight: the part after midnight belongs to the previous day's rule
            (dayOfWeek in days && minuteOfDay >= startMin) ||
                (((dayOfWeek + 5) % 7 + 1) in days && minuteOfDay < endMin)
        }
    }

    companion object {
        fun fromJson(o: JSONObject): AutoRule {
            val d = o.optJSONArray("days") ?: JSONArray()
            return AutoRule(
                id = o.getString("id"),
                prayerId = o.getString("prayer"),
                days = (0 until d.length()).map { d.getInt(it) }.toSet(),
                startMin = o.optInt("start", 0),
                endMin = o.optInt("end", 0),
                enabled = o.optBoolean("on", true),
                theme = if (o.isNull("theme")) null else o.optString("theme"),
                fontSize = if (o.isNull("fontSize")) null else o.optInt("fontSize"),
                autoScroll = if (o.isNull("auto")) null else o.optBoolean("auto"),
                section = if (o.isNull("section")) null else o.optString("section").ifBlank { null },
            )
        }
    }
}

/**
 * Settings live in SharedPreferences (DataStore needs Android 5). Reads come from a
 * process-wide cache; writes go to the cache at once and to disk in the background.
 * Version 0.5.x kept them in a DataStore file: it is read once, the first time.
 */
class SettingsRepo(context: Context) {
    private val app = context.applicationContext

    fun get(): AppSettings = Store.get(app)

    /** Same as get(); kept for the call sites from the DataStore days. */
    fun getBlocking(): AppSettings = get()

    fun update(block: (AppSettings) -> AppSettings) = Store.update(app, block)
}

object Store {
    private const val FILE = "settings"
    @Volatile private var cache: AppSettings? = null
    private val listeners = java.util.concurrent.CopyOnWriteArrayList<(AppSettings) -> Unit>()

    fun addListener(l: (AppSettings) -> Unit) { listeners.add(l) }
    fun removeListener(l: (AppSettings) -> Unit) { listeners.remove(l) }

    private fun prefs(c: Context): SharedPreferences = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun get(c: Context): AppSettings = cache ?: synchronized(this) {
        cache ?: run {
            val p = prefs(c)
            if (!p.getBoolean(K_MIGRATED, false)) LegacyDataStore.migrate(c, p)
            read(p)
        }.also { cache = it }
    }

    fun update(c: Context, block: (AppSettings) -> AppSettings) {
        val s: AppSettings
        synchronized(this) {
            s = block(get(c))
            cache = s
            write(prefs(c).edit(), s).apply()
        }
        val main = android.os.Looper.getMainLooper()
        if (android.os.Looper.myLooper() == main) listeners.forEach { it(s) }
        else android.os.Handler(main).post { listeners.forEach { it(s) } }
    }

    const val K_MIGRATED = "_migratedFromDataStore"

    fun read(p: SharedPreferences): AppSettings {
        val d = AppSettings()
        fun str(k: String, def: String) = runCatching { p.getString(k, null) }.getOrNull() ?: def
        fun int(k: String, def: Int) = runCatching { p.getInt(k, def) }.getOrDefault(def)
        fun bool(k: String, def: Boolean) = runCatching { p.getBoolean(k, def) }.getOrDefault(def)
        fun flt(k: String, def: Float) = runCatching { p.getFloat(k, def) }.getOrDefault(def)
        fun lng(k: String, def: Long) = runCatching { p.getLong(k, def) }.getOrDefault(def)
        fun dbl(k: String, def: Double) = runCatching { p.getString(k, null)?.toDouble() }.getOrNull() ?: def
        fun has(k: String) = p.contains(k)
        return AppSettings(
            theme = str("theme", d.theme).let { if (it == "dark") "dark" else it },
            fontSize = int("fontSize", d.fontSize),
            fontFamily = str("fontFamily", d.fontFamily),
            textColor = int("textColor", d.textColor),
            instrColor = int("instrColor", d.instrColor),
            lineHeight = flt("lineHeight", d.lineHeight),
            align = str("align", d.align),
            nikud = bool("nikud", d.nikud),
            teamim = bool("teamim", d.teamim),
            divineName = str("divineName", d.divineName),
            margin = int("margin", d.margin),
            keepScreenOn = bool("keepScreenOn", d.keepScreenOn),
            volumeKeysPage = bool("volumeKeysPage", d.volumeKeysPage),
            volumeKeys = if (has("volumeKeys")) str("volumeKeys", d.volumeKeys) else if (bool("volumeKeysPage", true)) "page" else "off",
            tapPaging = bool("tapPaging", d.tapPaging),
            fontFile = str("fontFile", d.fontFile),
            fullScreen = bool("fullScreen", d.fullScreen),
            dynamicColor = bool("dynamicColor", d.dynamicColor),
            uiColor = if (has("uiColor")) str("uiColor", d.uiColor) else if (bool("dynamicColor", false)) "system" else d.uiColor,
            clock = bool("clock", d.clock),
            alert = bool("alert", d.alert),
            purimDate = str("purimDate", d.purimDate),
            gender = str("gender", d.gender),
            alertMinutes = int("alertMinutes", d.alertMinutes),
            alertSeconds = int("alertSeconds", d.alertSeconds),
            alertAll = bool("alertAll", d.alertAll),
            alertPrayers = if (has("alertPrayers")) strList(str("alertPrayers", "[]")).toSet() else d.alertPrayers,
            tehillimMode = str("tehillimMode", d.tehillimMode),
            tehillimPerDay = int("tehillimPerDay", d.tehillimPerDay),
            tehillimStart = lng("tehillimStart", d.tehillimStart),
            tehillimDays = if (has("tehillimDays")) strList(str("tehillimDays", "[]")).mapNotNull { it.toIntOrNull() }.toSet() else d.tehillimDays,
            tehillimYomTov = bool("tehillimYomTov", d.tehillimYomTov),
            tehillimReminder = bool("tehillimReminder", d.tehillimReminder),
            tehillimReminderMin = int("tehillimReminderMin", d.tehillimReminderMin),
            reminderSound = str("reminderSound", d.reminderSound),
            keyScrollLines = int("keyScrollLines", d.keyScrollLines),
            digitSpeedKeys = bool("digitSpeedKeys", d.digitSpeedKeys),
            homeOrder = if (has("homeOrder")) strList(str("homeOrder", "[]")) else d.homeOrder,
            homeHidden = if (has("homeHidden")) strList(str("homeHidden", "[]")).toSet() else d.homeHidden,
            currentFirst = bool("currentFirst", d.currentFirst),
            customPrayers = if (has("customPrayers")) runCatching {
                JSONArray(str("customPrayers", "[]")).let { a -> (0 until a.length()).map { CustomPrayer.fromJson(a.getJSONObject(it)) } }
            }.getOrDefault(d.customPrayers) else d.customPrayers,
            nusach = str("nusach", d.nusach),
            withMinyan = bool("withMinyan", d.withMinyan),
            autoScroll = bool("autoScroll", d.autoScroll),
            scrollSpeed = int("scrollSpeed", d.scrollSpeed),
            cityId = str("cityId", d.cityId),
            gpsLat = dbl("gpsLat", d.gpsLat),
            gpsLon = dbl("gpsLon", d.gpsLon),
            gpsElevation = dbl("gpsElevation", d.gpsElevation),
            gpsTz = str("gpsTz", d.gpsTz),
            reminders = if (has("reminders")) runCatching {
                JSONArray(str("reminders", "[]")).let { a -> (0 until a.length()).map { Reminder.fromJson(a.getJSONObject(it)) } }
            }.getOrDefault(d.reminders) else d.reminders,
            rules = if (has("rules")) runCatching {
                JSONArray(str("rules", "[]")).let { a -> (0 until a.length()).map { AutoRule.fromJson(a.getJSONObject(it)) } }
            }.getOrDefault(d.rules) else d.rules,
        )
    }

    fun write(e: SharedPreferences.Editor, s: AppSettings): SharedPreferences.Editor = e
        .putString("theme", s.theme)
        .putInt("fontSize", s.fontSize)
        .putString("fontFamily", s.fontFamily)
        .putInt("textColor", s.textColor)
        .putInt("instrColor", s.instrColor)
        .putFloat("lineHeight", s.lineHeight)
        .putString("align", s.align)
        .putBoolean("nikud", s.nikud)
        .putBoolean("teamim", s.teamim)
        .putString("divineName", s.divineName)
        .putInt("margin", s.margin)
        .putBoolean("keepScreenOn", s.keepScreenOn)
        .putBoolean("volumeKeysPage", s.volumeKeys != "off")
        .putString("volumeKeys", s.volumeKeys)
        .putBoolean("tapPaging", s.tapPaging)
        .putString("fontFile", s.fontFile)
        .putBoolean("fullScreen", s.fullScreen)
        .putBoolean("dynamicColor", s.dynamicColor)
        .putString("uiColor", s.uiColor)
        .putBoolean("clock", s.clock)
        .putBoolean("alert", s.alert)
        .putString("purimDate", s.purimDate)
        .putString("gender", s.gender)
        .putInt("alertMinutes", s.alertMinutes)
        .putInt("alertSeconds", s.alertSeconds)
        .putBoolean("alertAll", s.alertAll)
        .putString("alertPrayers", JSONArray(s.alertPrayers.toList()).toString())
        .putString("tehillimMode", s.tehillimMode)
        .putInt("tehillimPerDay", s.tehillimPerDay)
        .putLong("tehillimStart", s.tehillimStart)
        .putString("tehillimDays", JSONArray(s.tehillimDays.sorted().map { it.toString() }).toString())
        .putBoolean("tehillimYomTov", s.tehillimYomTov)
        .putBoolean("tehillimReminder", s.tehillimReminder)
        .putInt("tehillimReminderMin", s.tehillimReminderMin)
        .putString("reminderSound", s.reminderSound)
        .putInt("keyScrollLines", s.keyScrollLines)
        .putBoolean("digitSpeedKeys", s.digitSpeedKeys)
        .putString("homeOrder", JSONArray(s.homeOrder).toString())
        .putString("homeHidden", JSONArray(s.homeHidden.toList()).toString())
        .putBoolean("currentFirst", s.currentFirst)
        .putString("customPrayers", JSONArray(s.customPrayers.map { it.toJson() }).toString())
        .putString("nusach", s.nusach)
        .putBoolean("withMinyan", s.withMinyan)
        .putBoolean("autoScroll", s.autoScroll)
        .putInt("scrollSpeed", s.scrollSpeed)
        .putString("cityId", s.cityId)
        .putString("gpsLat", s.gpsLat.toString())
        .putString("gpsLon", s.gpsLon.toString())
        .putString("gpsElevation", s.gpsElevation.toString())
        .putString("gpsTz", s.gpsTz)
        .putString("reminders", JSONArray(s.reminders.map { it.toJson() }).toString())
        .putString("rules", JSONArray(s.rules.map { it.toJson() }).toString())
        .putBoolean(K_MIGRATED, true)

    private fun strList(s: String): List<String> =
        runCatching { JSONArray(s).let { a -> (0 until a.length()).map { a.getString(it) } } }.getOrDefault(emptyList())
}

/**
 * Reads the settings file of version 0.5.x (androidx DataStore, a small protobuf map) once,
 * into SharedPreferences. Keys and types are the same as before.
 */
object LegacyDataStore {
    fun migrate(c: Context, p: SharedPreferences) {
        val e = p.edit()
        runCatching {
            val f = java.io.File(c.filesDir, "datastore/settings.preferences_pb")
            if (f.isFile) decode(f.readBytes()).forEach { (k, v) ->
                when (v) {
                    is Boolean -> e.putBoolean(k, v)
                    is Float -> e.putFloat(k, v)
                    is Int -> e.putInt(k, v)
                    is Long -> e.putLong(k, v)
                    is Double -> e.putString(k, v.toString())
                    is String -> e.putString(k, v)
                }
            }
        }
        e.putBoolean(Store.K_MIGRATED, true).commit()
    }

    /** key -> Boolean | Float | Int | Long | Double | String. Unknown value kinds are skipped. */
    fun decode(b: ByteArray): Map<String, Any> {
        val out = LinkedHashMap<String, Any>()
        val top = Pb(b, 0, b.size)
        while (top.more()) {
            val (field, wire) = top.tag()
            if (field == 1 && wire == 2) {
                val entry = top.sub()
                var key: String? = null
                var value: Any? = null
                while (entry.more()) {
                    val (f, w) = entry.tag()
                    when {
                        f == 1 && w == 2 -> key = entry.string()
                        f == 2 && w == 2 -> value = valueOf(entry.sub())
                        else -> entry.skip(w)
                    }
                }
                if (key != null && value != null) out[key] = value
            } else top.skip(wire)
        }
        return out
    }

    private fun valueOf(v: Pb): Any? {
        var r: Any? = null
        while (v.more()) {
            val (f, w) = v.tag()
            r = when {
                f == 1 && w == 0 -> v.varint() != 0L
                f == 2 && w == 5 -> java.lang.Float.intBitsToFloat(v.fixed32())
                f == 3 && w == 0 -> v.varint().toInt()
                f == 4 && w == 0 -> v.varint()
                f == 5 && w == 2 -> v.string()
                f == 7 && w == 1 -> java.lang.Double.longBitsToDouble(v.fixed64())
                else -> { v.skip(w); r }
            }
        }
        return r
    }

    private class Pb(val b: ByteArray, var pos: Int, val end: Int) {
        fun more() = pos < end
        fun varint(): Long {
            var shift = 0; var r = 0L
            while (true) {
                val x = b[pos++].toInt() and 0xFF
                r = r or ((x and 0x7F).toLong() shl shift)
                if (x and 0x80 == 0) return r
                shift += 7
            }
        }
        fun tag(): Pair<Int, Int> { val t = varint().toInt(); return (t ushr 3) to (t and 7) }
        fun sub(): Pb { val n = varint().toInt(); val s = Pb(b, pos, pos + n); pos += n; return s }
        fun string(): String { val n = varint().toInt(); val s = String(b, pos, n, Charsets.UTF_8); pos += n; return s }
        fun fixed32(): Int { var r = 0; for (i in 0 until 4) r = r or ((b[pos++].toInt() and 0xFF) shl (8 * i)); return r }
        fun fixed64(): Long { var r = 0L; for (i in 0 until 8) r = r or ((b[pos++].toLong() and 0xFF) shl (8 * i)); return r }
        fun skip(wire: Int) {
            when (wire) {
                0 -> varint()
                1 -> pos += 8
                2 -> { val n = varint().toInt(); pos += n }
                5 -> pos += 4
                else -> pos = end
            }
        }
    }
}

/** Whether שמירת ערנות runs in this prayer. */
fun AppSettings.alertFor(prayerId: String): Boolean = alert && (alertAll || prayerId in alertPrayers)

/** The toolbar switch: turns שמירת ערנות on or off for one prayer, keeping the others as they were. */
fun AppSettings.toggleAlertFor(prayerId: String, allIds: List<String>): AppSettings =
    if (alertFor(prayerId)) {
        if (alertAll) copy(alertAll = false, alertPrayers = allIds.toSet() - prayerId) else copy(alertPrayers = alertPrayers - prayerId)
    } else {
        if (!alert) copy(alert = true, alertAll = false, alertPrayers = setOf(prayerId)) else copy(alertPrayers = alertPrayers + prayerId)
    }
