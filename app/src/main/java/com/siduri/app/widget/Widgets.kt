package com.siduri.app.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.LocalSize
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import com.siduri.app.MainActivity
import com.siduri.app.data.SettingsRepo
import com.siduri.app.prayer.DayModel
import com.siduri.app.prayer.Prayers
import com.siduri.app.prayer.orderedPrayers
import com.siduri.app.zmanim.ZmanKey
import com.siduri.app.zmanim.ZmanimCalc
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object Widgets {
    suspend fun updateAll(context: Context) {
        runCatching { CurrentPrayerWidget().updateAll(context) }
        runCatching { CustomPrayerWidget().updateAll(context) }
        runCatching { ZmanimWidget().updateAll(context) }
    }
}

private val WIDGET_SIZES = SizeMode.Responsive(
    setOf(
        androidx.compose.ui.unit.DpSize(110.dp, 80.dp), androidx.compose.ui.unit.DpSize(180.dp, 110.dp),
        androidx.compose.ui.unit.DpSize(180.dp, 180.dp), androidx.compose.ui.unit.DpSize(250.dp, 250.dp),
        androidx.compose.ui.unit.DpSize(320.dp, 180.dp), androidx.compose.ui.unit.DpSize(320.dp, 320.dp),
    ),
)

// Day/night colors (the widget follows the system theme)
private val Bg = ColorProvider(day = Color(0xF2FFF8EC), night = Color(0xF2141210))
private val Fg = ColorProvider(day = Color(0xFF1B1B1B), night = Color(0xFFEDE6DA))
private val Sub = ColorProvider(day = Color(0xFF6B5B3E), night = Color(0xFFB3A48A))
private val Accent = ColorProvider(day = Color(0xFF7A4F00), night = Color(0xFFF2BD62))

private fun openIntent(context: Context, prayerId: String?): Intent =
    if (prayerId == null) Intent(context, MainActivity::class.java).setAction(Intent.ACTION_MAIN)
    else MainActivity.intentFor(context, prayerId).setData(android.net.Uri.parse("siduri://open/$prayerId"))

@Composable
private fun Card(content: @Composable () -> Unit, onClick: Intent) {
    Column(
        modifier = GlanceModifier.fillMaxSize().background(Bg).cornerRadius(14.dp).padding(8.dp)
            .clickable(actionStartActivity(onClick)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) { content() }
}

@Composable
private fun PrayerCard(context: Context, label: String, title: String, sub: String, prayerId: String?) {
    val size = LocalSize.current
    val k = (minOf(size.width.value / 110f, size.height.value / 80f)).coerceIn(1f, 2.2f)
    Card(onClick = openIntent(context, prayerId), content = {
        Text(label, style = TextStyle(color = Sub, fontSize = (11 * k).sp, textAlign = TextAlign.Center), modifier = GlanceModifier.fillMaxWidth())
        Text(title, style = TextStyle(color = Accent, fontSize = (22 * k).sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
            modifier = GlanceModifier.fillMaxWidth(), maxLines = 1)
        if (sub.isNotBlank()) {
            Text(sub, style = TextStyle(color = Fg, fontSize = (12 * k).sp, textAlign = TextAlign.Center), modifier = GlanceModifier.fillMaxWidth(), maxLines = 2)
        }
    })
}

/** Tap to open the prayer of this hour. */
class CurrentPrayerWidget : GlanceAppWidget() {
    // a few fixed layouts by size (Exact mode failed on some launchers)
    override val sizeMode: SizeMode = WIDGET_SIZES

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val s = SettingsRepo(context).get()
        val day = DayModel.compute(s)
        val list = orderedPrayers(s, day)
        provideContent {
            val p = list.firstOrNull()
            if (p == null) PrayerCard(context, day.hebrewDate, "שבת שלום", "", null)
            else PrayerCard(context, "תפילה עכשיו", p.title, day.hebrewDate, MainActivity.CURRENT)
        }
    }
}

/** A prayer the user picked when adding the widget. */
class CustomPrayerWidget : GlanceAppWidget() {
    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition
    override val sizeMode: SizeMode = WIDGET_SIZES

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val s = SettingsRepo(context).get()
        val day = DayModel.compute(s)
        provideContent {
            val prefs = currentState<Preferences>()
            val p = prefs[PRAYER_KEY]?.let { com.siduri.app.prayer.findPrayer(s, it) }
            when {
                p == null -> PrayerCard(context, "אמרי פי", "בחרו תפילה", "", null)
                day.restDay || day.isForbidden(p) -> PrayerCard(context, p.title, "שבת שלום", "", null)
                else -> PrayerCard(context, "אמרי פי", p.title, "", p.id)
            }
        }
    }

    companion object {
        val PRAYER_KEY = stringPreferencesKey("prayer")
    }
}

/** Today's zmanim; the next one is highlighted. */
class ZmanimWidget : GlanceAppWidget() {
    // a few fixed layouts by size (Exact mode failed on some launchers)
    override val sizeMode: SizeMode = WIDGET_SIZES

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val s = SettingsRepo(context).get()
        val day = DayModel.compute(s)
        val now = Date()
        val list = ZmanimCalc.zmanim(day.civilToday, day.place).filter { it.key != ZmanKey.CHATZOS_LAYLA }
        val next = list.firstOrNull { it.time.after(now) }?.key
        val fmt = SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = TimeZone.getTimeZone(day.place.tz) }
        provideContent { ZmanimContent(context, day, list.map { Triple(it.key, fmt.format(it.time), it.time.before(now)) }, next) }
    }
}

@Composable
private fun ZmanimContent(
    context: Context,
    day: DayModel,
    rows: List<Triple<ZmanKey, String, Boolean>>,
    next: ZmanKey?,
) {
    val size = LocalSize.current
    // two columns when wide; text grows with the room there is
    val cols = if (size.width.value >= 300f && rows.size > 6) 2 else 1
    val perCol = (rows.size + cols - 1) / cols
    val rowH = ((size.height.value - 30f) / perCol).coerceAtLeast(14f)
    val fs = (rowH * 0.62f).coerceIn(12f, minOf(20f, size.width.value / cols / 11f).coerceAtLeast(12f))
    Column(
        modifier = GlanceModifier.fillMaxSize().background(Bg).cornerRadius(14.dp).padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        Text(
            "${day.hebrewDate} · ${day.place.name}",
            style = TextStyle(color = Accent, fontSize = (fs + 1).sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
            modifier = GlanceModifier.fillMaxWidth().clickable(actionStartActivity(openIntent(context, null))),
            maxLines = 1,
        )
        Spacer(GlanceModifier.height(2.dp))
        if (cols == 1) {
            LazyColumn(GlanceModifier.fillMaxWidth()) {
                items(rows) { r -> ZmanRow(r, r.first == next, fs) }
            }
        } else {
            Row(GlanceModifier.fillMaxSize()) {
                for (c in 0 until cols) {  // the first half comes first in the reading direction
                    Column(GlanceModifier.defaultWeight().padding(horizontal = 4.dp)) {
                        rows.drop(c * perCol).take(perCol).forEach { r -> ZmanRow(r, r.first == next, fs) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ZmanRow(r: Triple<ZmanKey, String, Boolean>, isNext: Boolean, fs: Float) {
    val (k, t, past) = r
    val style = TextStyle(color = if (isNext) Accent else if (past) Sub else Fg, fontSize = fs.sp,
        fontWeight = if (isNext) FontWeight.Bold else FontWeight.Normal)
    Row(GlanceModifier.fillMaxWidth().padding(vertical = 1.dp)) {
        // Text order follows the system layout direction; align each cell to the right for Hebrew.
        Text(t, style = style.copy(textAlign = TextAlign.Left), modifier = GlanceModifier.defaultWeight(), maxLines = 1)
        Text(k.label, style = style.copy(textAlign = TextAlign.Right), modifier = GlanceModifier.defaultWeight(), maxLines = 1)
    }
}

