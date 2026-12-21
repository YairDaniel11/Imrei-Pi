package com.siduri.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.widget.RemoteViews
import com.siduri.app.MainActivity
import com.siduri.app.R
import com.siduri.app.data.AppSettings
import com.siduri.app.data.SettingsRepo
import com.siduri.app.prayer.DayModel
import com.siduri.app.prayer.findPrayer
import com.siduri.app.prayer.orderedPrayers
import com.siduri.app.reminders.PI_FLAGS
import com.siduri.app.ui.Theme
import com.siduri.app.ui.Themes
import com.siduri.app.zmanim.ZmanKey
import com.siduri.app.zmanim.ZmanimCalc
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Home-screen widgets, as plain RemoteViews (they work from Android 4.4). */
object Widgets {
    fun updateAll(context: Context) {
        val c = context.applicationContext
        Thread {
            runCatching { update(c, CurrentPrayerWidgetReceiver::class.java) }
            runCatching { update(c, CustomPrayerWidgetReceiver::class.java) }
            runCatching { update(c, ZmanimWidgetReceiver::class.java) }
        }.start()
    }

    private fun update(c: Context, cls: Class<*>) {
        val m = AppWidgetManager.getInstance(c)
        val ids = m.getAppWidgetIds(ComponentName(c, cls))
        if (ids.isEmpty()) return
        val s = SettingsRepo(c).get()
        for (id in ids) {
            val v = when (cls) {
                CurrentPrayerWidgetReceiver::class.java -> current(c, s)
                CustomPrayerWidgetReceiver::class.java -> custom(c, s, id)
                else -> zmanim(c, s)
            }
            m.updateAppWidget(id, v)
        }
    }

    private fun theme(s: AppSettings): Theme {
        val night = runCatching { DayModel.compute(s).current == "svc:maariv" }.getOrDefault(false)
        return Themes.resolve(s.theme, night, false)
    }

    private fun openIntent(c: Context, prayerId: String?, code: Int): PendingIntent {
        val i = if (prayerId == null) Intent(c, MainActivity::class.java).setAction(Intent.ACTION_MAIN).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        else MainActivity.intentFor(c, prayerId).setData(android.net.Uri.parse("siduri://open/$prayerId"))
        return PendingIntent.getActivity(c, code, i, PI_FLAGS)
    }

    private fun card(c: Context, t: Theme, label: String, title: String, sub: String, prayerId: String?, code: Int): RemoteViews =
        RemoteViews(c.packageName, R.layout.widget_prayer).apply {
            setInt(R.id.widget_root, "setBackgroundResource", if (t.dark) R.drawable.widget_bg_dark else R.drawable.widget_bg_light)
            setTextViewText(R.id.widget_label, label)
            setTextColor(R.id.widget_label, t.sub)
            setTextViewText(R.id.widget_title, title)
            setTextColor(R.id.widget_title, t.readerAccent)
            setTextViewText(R.id.widget_sub, sub)
            setTextColor(R.id.widget_sub, t.text)
            setOnClickPendingIntent(R.id.widget_root, openIntent(c, prayerId, code))
        }

    /** Tap to open the prayer of this hour. */
    private fun current(c: Context, s: AppSettings): RemoteViews {
        val day = DayModel.compute(s)
        val p = orderedPrayers(s, day).firstOrNull()
        val t = theme(s)
        return if (p == null) card(c, t, day.hebrewDate, "שבת שלום", "", null, 1)
        else card(c, t, "תפילה עכשיו", p.title, day.hebrewDate, MainActivity.CURRENT, 1)
    }

    /** A prayer the user picked when adding the widget. */
    private fun custom(c: Context, s: AppSettings, id: Int): RemoteViews {
        val day = DayModel.compute(s)
        val p = prayerFor(c, id)?.let { findPrayer(s, it) }
        val t = theme(s)
        return when {
            p == null -> card(c, t, "אמרי פי", "בחרו תפילה", "", null, 1000 + id)
            day.restDay || day.isForbidden(p) -> card(c, t, p.title, "שבת שלום", "", null, 1000 + id)
            else -> card(c, t, "אמרי פי", p.title, "", p.id, 1000 + id)
        }
    }

    /** Today's zmanim; the next one in bold. */
    private fun zmanim(c: Context, s: AppSettings): RemoteViews {
        val day = DayModel.compute(s)
        val now = Date()
        val t = theme(s)
        val list = ZmanimCalc.zmanim(day.civilToday, day.place).filter { it.key != ZmanKey.CHATZOS_LAYLA }
        val next = list.firstOrNull { it.time.after(now) }?.key
        val fmt = SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = TimeZone.getTimeZone(day.place.tz) }
        val sb = SpannableStringBuilder()
        list.forEach { z ->
            val st = sb.length
            sb.append(fmt.format(z.time)).append("  ").append(z.key.label).append('\n')
            val color = when {
                z.key == next -> t.readerAccent
                z.time.before(now) -> t.sub
                else -> t.text
            }
            sb.setSpan(ForegroundColorSpan(color), st, sb.length - 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            if (z.key == next) sb.setSpan(StyleSpan(Typeface.BOLD), st, sb.length - 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        if (sb.isNotEmpty()) sb.delete(sb.length - 1, sb.length)
        return RemoteViews(c.packageName, R.layout.widget_zmanim).apply {
            setInt(R.id.widget_root, "setBackgroundResource", if (t.dark) R.drawable.widget_bg_dark else R.drawable.widget_bg_light)
            setTextViewText(R.id.widget_title, "${day.hebrewDate} · ${day.place.name}")
            setTextColor(R.id.widget_title, t.readerAccent)
            setTextViewText(R.id.widget_list, sb)
            setOnClickPendingIntent(R.id.widget_root, openIntent(c, null, 2))
        }
    }

    private fun prefs(c: Context) = c.getSharedPreferences("widgets", Context.MODE_PRIVATE)
    fun prayerFor(c: Context, widgetId: Int): String? = prefs(c).getString("w$widgetId", null)
    fun setPrayer(c: Context, widgetId: Int, prayerId: String) { prefs(c).edit().putString("w$widgetId", prayerId).commit() }
    fun forget(c: Context, ids: IntArray) { prefs(c).edit().apply { ids.forEach { remove("w$it") } }.apply() }
}

open class BaseWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = Widgets.updateAll(context)
}

class CurrentPrayerWidgetReceiver : BaseWidget()
class ZmanimWidgetReceiver : BaseWidget()
class CustomPrayerWidgetReceiver : BaseWidget() {
    override fun onDeleted(context: Context, ids: IntArray) = Widgets.forget(context, ids)
}
