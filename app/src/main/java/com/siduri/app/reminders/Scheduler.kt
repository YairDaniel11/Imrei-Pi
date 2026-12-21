package com.siduri.app.reminders

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.app.Notification
import com.siduri.app.MainActivity
import com.siduri.app.R
import com.siduri.app.data.SettingsRepo
import com.siduri.app.widget.Widgets
import com.siduri.app.zmanim.Place
import com.siduri.app.zmanim.ZmanKey
import com.siduri.app.zmanim.ZmanimCalc
import com.siduri.app.zmanim.todayAt
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Keeps the system alarms in step with the settings: one alarm per enabled
 * reminder (its next occurrence), plus one alarm at the next point where the
 * current prayer changes, to refresh the widgets.
 */
/** FLAG_IMMUTABLE exists from Android 6 (and is required from 12). */
val PI_FLAGS: Int = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0)

object Scheduler {
    const val CHANNEL = "reminders"
    private const val ACTION_REMINDER = "com.siduri.app.REMINDER"
    private const val ACTION_TICK = "com.siduri.app.TICK"
    private const val ACTION_TEHILLIM = "com.siduri.app.TEHILLIM"
    private const val PREFS = "alarms"

    /** The sound for reminders: the alarm tone, the notification tone, a chosen ringtone, or none. */
    fun soundUri(sound: String): Uri? = when (sound) {
        "silent" -> null
        "notification" -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        "alarm", "" -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        else -> Uri.parse(sound)
    }

    @android.annotation.TargetApi(21)
    private fun attrs(sound: String): AudioAttributes = AudioAttributes.Builder()
        .setUsage(if (sound == "notification" || sound == "silent") AudioAttributes.USAGE_NOTIFICATION else AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    /**
     * A channel's sound cannot change after it is created, so each sound choice
     * gets its own channel, and channels for other choices are removed.
     */
    fun channelFor(context: Context, sound: String): String {
        val id = CHANNEL + "_" + Integer.toHexString(sound.hashCode())
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notificationChannels.filter { it.id.startsWith(CHANNEL) && it.id != id }.forEach { nm.deleteNotificationChannel(it.id) }
            if (nm.getNotificationChannel(id) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(id, "תזכורות זמנים", NotificationManager.IMPORTANCE_HIGH).apply {
                        description = "תזכורת לפני זמן הלכתי"
                        setSound(soundUri(sound), attrs(sound))
                        enableVibration(sound != "silent")
                    },
                )
            }
        }
        return id
    }

    fun ensureChannel(context: Context) {
        channelFor(context, SettingsRepo(context).getBlocking().reminderSound)
    }

    /** Plays the chosen sound once, for the "test" button in settings. */
    fun preview(context: Context, sound: String): Ringtone? {
        val uri = soundUri(sound) ?: return null
        return runCatching {
            RingtoneManager.getRingtone(context, uri)?.apply {
                if (Build.VERSION.SDK_INT >= 21) audioAttributes = attrs(sound)
                else setLegacyStream(this, sound)
                play()
            }
        }.getOrNull()
    }

    @Suppress("DEPRECATION")
    private fun setLegacyStream(r: Ringtone, sound: String) {
        r.streamType = if (sound == "notification") android.media.AudioManager.STREAM_NOTIFICATION else android.media.AudioManager.STREAM_ALARM
    }

    fun rescheduleAll(context: Context) {
        val app = context.applicationContext
        val am = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val settings = SettingsRepo(app).getBlocking()
        val place = Place.from(settings)
        val now = Date()
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        // cancel what we scheduled last time
        prefs.getStringSet("ids", emptySet())!!.forEach { id ->
            am.cancel(reminderIntent(app, id, null, 0, 0L))
        }
        val scheduled = mutableSetOf<String>()
        for (r in settings.reminders.filter { it.enabled }) {
            val key = runCatching { ZmanKey.valueOf(r.zman) }.getOrNull() ?: continue
            val today = todayAt(place, now)
            val at = (0..7).asSequence()
                .mapNotNull { d -> ZmanimCalc.time(today.plusDays(d.toLong()), place, key) }
                .map { Date(it.time - r.minutesBefore * 60_000L) to it }
                .firstOrNull { it.first.after(now) } ?: continue
            set(am, at.first.time, reminderIntent(app, r.id, key, r.minutesBefore, at.second.time))
            scheduled += r.id
        }
        prefs.edit().putStringSet("ids", scheduled).apply()

        // daily Tehillim reminder, on the next weekday at the chosen time
        am.cancel(tehillimIntent(app))
        if (settings.tehillimReminder) nextTehillim(place, settings.tehillimReminderMin, now)?.let { set(am, it, tehillimIntent(app)) }

        // next prayer-change boundary for the widgets
        val today = todayAt(place, now)
        val keys = setOf(ZmanKey.ALOS, ZmanKey.CHATZOS, ZmanKey.SUNSET)
        val next = (ZmanimCalc.zmanim(today, place) + ZmanimCalc.zmanim(today.plusDays(1), place))
            .filter { it.key in keys && it.time.after(now) }
            .minByOrNull { it.time }?.time?.time
        val midnight = today.plusDays(1).startMillis(place.timeZone) + 60_000
        val tick = minOf(next ?: midnight, midnight) + 5_000
        am.set(AlarmManager.RTC, tick, tickIntent(app))
    }

    private fun set(am: AlarmManager, at: Long, pi: PendingIntent) {
        val exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        when {
            exact && Build.VERSION.SDK_INT >= 23 -> am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            exact -> am.setExact(AlarmManager.RTC_WAKEUP, at, pi)
            else -> am.setWindow(AlarmManager.RTC_WAKEUP, at, 60_000, pi)
        }
    }

    private fun reminderIntent(context: Context, id: String, key: ZmanKey?, minutes: Int, zmanTime: Long): PendingIntent {
        val i = Intent(context, AlarmReceiver::class.java).setAction(ACTION_REMINDER)
            .setData(android.net.Uri.parse("siduri://reminder/$id"))
            .putExtra("id", id).putExtra("zman", key?.name).putExtra("min", minutes).putExtra("time", zmanTime)
        return PendingIntent.getBroadcast(context, 0, i, PI_FLAGS)
    }

    /** Next time at [minutes] past midnight that is not on Shabbat or Yom Tov (from candle lighting on the eve). */
    fun nextTehillim(place: Place, minutes: Int, now: Date): Long? {
        val today = todayAt(place, now)
        for (d in 0..10) {
            val date = today.plusDays(d.toLong())
            val at = date.startMillis(place.timeZone) + minutes * 60_000L
            if (at <= now.time) continue
            if (com.siduri.app.prayer.isAssurBemelacha(date, place.israel)) continue
            if (com.siduri.app.prayer.isAssurBemelacha(date.plusDays(1), place.israel)) {
                val candles = ZmanimCalc.time(date, place, ZmanKey.CANDLES) ?: ZmanimCalc.time(date, place, ZmanKey.SUNSET)
                if (candles != null && at >= candles.time) continue
            }
            return at
        }
        return null
    }

    private fun tehillimIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context, 2, Intent(context, AlarmReceiver::class.java).setAction(ACTION_TEHILLIM),
            PI_FLAGS,
        )

    private fun notifyTehillim(context: Context) {
        val settings = SettingsRepo(context).getBlocking()
        val place = Place.from(settings)
        val label = runCatching {
            com.siduri.app.prayer.Tehillim.portion(settings, todayAt(place, Date()), place.israel).first
        }.getOrDefault("")
        val channel = channelFor(context, settings.reminderSound)
        val tap = PendingIntent.getActivity(
            context, 99, MainActivity.intentFor(context, com.siduri.app.prayer.Tehillim.ID_DAILY),
            PI_FLAGS,
        )
        val sound = soundUri(settings.reminderSound)
        val n = builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("תהילים יומי")
            .setContentText(label)
            .setPriority(Notification.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(tap)
            .apply {
                if (sound != null) setSound(sound, if (settings.reminderSound == "notification") android.media.AudioManager.STREAM_NOTIFICATION else android.media.AudioManager.STREAM_ALARM)
                if (settings.reminderSound != "silent") setVibrate(longArrayOf(0, 400, 200, 400))
            }
            .build()
        runCatching { (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(500, n) }
    }

    private fun tickIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context, 1, Intent(context, AlarmReceiver::class.java).setAction(ACTION_TICK),
            PI_FLAGS,
        )

    /** Which prayer a reminder's notification opens. */
    fun prayerFor(key: ZmanKey): String? = when (key) {
        ZmanKey.ALOS, ZmanKey.MISHEYAKIR, ZmanKey.SUNRISE, ZmanKey.SOF_SHMA_MGA, ZmanKey.SOF_SHMA_GRA,
        ZmanKey.SOF_TFILA_MGA, ZmanKey.SOF_TFILA_GRA -> "svc:shacharit"
        ZmanKey.CHATZOS, ZmanKey.MINCHA_GEDOLA, ZmanKey.MINCHA_KETANA, ZmanKey.PLAG, ZmanKey.SUNSET -> "svc:mincha"
        ZmanKey.TZEIT, ZmanKey.TZEIT_RT, ZmanKey.CHATZOS_LAYLA -> "svc:maariv"
        ZmanKey.CANDLES -> null
    }

    @Suppress("DEPRECATION")
    private fun builder(context: Context, channel: String): Notification.Builder =
        (if (Build.VERSION.SDK_INT >= 26) Notification.Builder(context, channel) else Notification.Builder(context))
            .also { if (Build.VERSION.SDK_INT >= 21) it.setCategory(Notification.CATEGORY_REMINDER) }

    internal fun handle(context: Context, intent: Intent) {
        if (intent.action == ACTION_REMINDER) notify(context, intent)
        if (intent.action == ACTION_TEHILLIM) notifyTehillim(context)
        rescheduleAll(context)
    }

    private fun notify(context: Context, intent: Intent) {
        val key = intent.getStringExtra("zman")?.let { runCatching { ZmanKey.valueOf(it) }.getOrNull() } ?: return
        val min = intent.getIntExtra("min", 0)
        val time = intent.getLongExtra("time", 0L)
        val settings = SettingsRepo(context).getBlocking()
        val tz = TimeZone.getTimeZone(Place.from(settings).tz)
        val hhmm = SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = tz }.format(Date(time))
        val text = if (min > 0) "${key.label} בעוד $min דקות ($hhmm)" else "${key.label} עכשיו ($hhmm)"
        val channel = channelFor(context, settings.reminderSound)
        val open = prayerFor(key)
        val tap = PendingIntent.getActivity(
            context, key.ordinal + 100,
            if (open != null) MainActivity.intentFor(context, open)
            else Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PI_FLAGS,
        )
        val sound = soundUri(settings.reminderSound)
        val n = builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(key.label)
            .setContentText(text)
            .setPriority(Notification.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(tap)
            .apply {
                // before Android 8 the sound is set on each notification
                if (sound != null) setSound(sound, if (settings.reminderSound == "notification") android.media.AudioManager.STREAM_NOTIFICATION else android.media.AudioManager.STREAM_ALARM)
                if (settings.reminderSound != "silent") setVibrate(longArrayOf(0, 400, 200, 400))
            }
            .build()
        runCatching { (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(key.ordinal + 1, n) }
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        Thread {
            try {
                runCatching { Scheduler.handle(context.applicationContext, intent) }
                runCatching { Widgets.updateAll(context.applicationContext) }
            } finally { pending.finish() }
        }.start()
    }
}

/** Boot, clock and time-zone changes, app update: alarms are lost or stale. */
class SystemReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        Thread {
            try {
                runCatching { Scheduler.rescheduleAll(context.applicationContext) }
                runCatching { Widgets.updateAll(context.applicationContext) }
            } finally { pending.finish() }
        }.start()
    }
}
