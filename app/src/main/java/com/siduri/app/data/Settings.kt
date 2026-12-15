package com.siduri.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/** Everything the user can set. Colors are ARGB ints; 0 means "theme default". */
data class AppSettings(
    // תצוגה
    val theme: String = "system",          // system | light | dark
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
    val keepScreenOn: Boolean = true,
    val volumeKeysPage: Boolean = true,
    // תוכן
    val nusach: String = "edot_mizrach",   // edot_mizrach | sfard | ashkenaz
    val withMinyan: Boolean = true,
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
)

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
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("prayer", prayerId).put("days", JSONArray(days.sorted()))
        .put("start", startMin).put("end", endMin).put("on", enabled)
        .put("theme", theme ?: JSONObject.NULL)
        .put("fontSize", fontSize ?: JSONObject.NULL)
        .put("auto", autoScroll ?: JSONObject.NULL)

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
            )
        }
    }
}

object Keys {
    val theme = stringPreferencesKey("theme")
    val fontSize = intPreferencesKey("fontSize")
    val fontFamily = stringPreferencesKey("fontFamily")
    val textColor = intPreferencesKey("textColor")
    val instrColor = intPreferencesKey("instrColor")
    val lineHeight = floatPreferencesKey("lineHeight")
    val align = stringPreferencesKey("align")
    val nikud = booleanPreferencesKey("nikud")
    val teamim = booleanPreferencesKey("teamim")
    val divineName = stringPreferencesKey("divineName")
    val margin = intPreferencesKey("margin")
    val keepScreenOn = booleanPreferencesKey("keepScreenOn")
    val volumeKeysPage = booleanPreferencesKey("volumeKeysPage")
    val nusach = stringPreferencesKey("nusach")
    val withMinyan = booleanPreferencesKey("withMinyan")
    val autoScroll = booleanPreferencesKey("autoScroll")
    val scrollSpeed = intPreferencesKey("scrollSpeed")
    val cityId = stringPreferencesKey("cityId")
    val gpsLat = doublePreferencesKey("gpsLat")
    val gpsLon = doublePreferencesKey("gpsLon")
    val gpsElevation = doublePreferencesKey("gpsElevation")
    val gpsTz = stringPreferencesKey("gpsTz")
    val reminders = stringPreferencesKey("reminders")
    val rules = stringPreferencesKey("rules")
}

private fun Preferences.toSettings(): AppSettings {
    val d = AppSettings()
    return AppSettings(
        theme = this[Keys.theme] ?: d.theme,
        fontSize = this[Keys.fontSize] ?: d.fontSize,
        fontFamily = this[Keys.fontFamily] ?: d.fontFamily,
        textColor = this[Keys.textColor] ?: d.textColor,
        instrColor = this[Keys.instrColor] ?: d.instrColor,
        lineHeight = this[Keys.lineHeight] ?: d.lineHeight,
        align = this[Keys.align] ?: d.align,
        nikud = this[Keys.nikud] ?: d.nikud,
        teamim = this[Keys.teamim] ?: d.teamim,
        divineName = this[Keys.divineName] ?: d.divineName,
        margin = this[Keys.margin] ?: d.margin,
        keepScreenOn = this[Keys.keepScreenOn] ?: d.keepScreenOn,
        volumeKeysPage = this[Keys.volumeKeysPage] ?: d.volumeKeysPage,
        nusach = this[Keys.nusach] ?: d.nusach,
        withMinyan = this[Keys.withMinyan] ?: d.withMinyan,
        autoScroll = this[Keys.autoScroll] ?: d.autoScroll,
        scrollSpeed = this[Keys.scrollSpeed] ?: d.scrollSpeed,
        cityId = this[Keys.cityId] ?: d.cityId,
        gpsLat = this[Keys.gpsLat] ?: d.gpsLat,
        gpsLon = this[Keys.gpsLon] ?: d.gpsLon,
        gpsElevation = this[Keys.gpsElevation] ?: d.gpsElevation,
        gpsTz = this[Keys.gpsTz] ?: d.gpsTz,
        reminders = this[Keys.reminders]?.let { s ->
            runCatching { JSONArray(s).let { a -> (0 until a.length()).map { Reminder.fromJson(a.getJSONObject(it)) } } }
                .getOrNull()
        } ?: d.reminders,
        rules = this[Keys.rules]?.let { s ->
            runCatching { JSONArray(s).let { a -> (0 until a.length()).map { AutoRule.fromJson(a.getJSONObject(it)) } } }
                .getOrNull()
        } ?: d.rules,
    )
}

class SettingsRepo(private val context: Context) {
    val flow: Flow<AppSettings> = context.dataStore.data.map { it.toSettings() }

    suspend fun get(): AppSettings = flow.first()

    /** For broadcast receivers and widgets that cannot suspend comfortably. */
    fun getBlocking(): AppSettings = runBlocking { get() }

    suspend fun update(block: (AppSettings) -> AppSettings) {
        context.dataStore.edit { p ->
            val s = block(p.toSettings())
            p[Keys.theme] = s.theme
            p[Keys.fontSize] = s.fontSize
            p[Keys.fontFamily] = s.fontFamily
            p[Keys.textColor] = s.textColor
            p[Keys.instrColor] = s.instrColor
            p[Keys.lineHeight] = s.lineHeight
            p[Keys.align] = s.align
            p[Keys.nikud] = s.nikud
            p[Keys.teamim] = s.teamim
            p[Keys.divineName] = s.divineName
            p[Keys.margin] = s.margin
            p[Keys.keepScreenOn] = s.keepScreenOn
            p[Keys.volumeKeysPage] = s.volumeKeysPage
            p[Keys.nusach] = s.nusach
            p[Keys.withMinyan] = s.withMinyan
            p[Keys.autoScroll] = s.autoScroll
            p[Keys.scrollSpeed] = s.scrollSpeed
            p[Keys.cityId] = s.cityId
            p[Keys.gpsLat] = s.gpsLat
            p[Keys.gpsLon] = s.gpsLon
            p[Keys.gpsElevation] = s.gpsElevation
            p[Keys.gpsTz] = s.gpsTz
            p[Keys.reminders] = JSONArray(s.reminders.map { it.toJson() }).toString()
            p[Keys.rules] = JSONArray(s.rules.map { it.toJson() }).toString()
        }
    }
}
