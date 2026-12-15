package com.siduri.app.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.siduri.app.data.AppSettings
import com.siduri.app.data.SettingsRepo
import com.siduri.app.reminders.Scheduler
import com.siduri.app.widget.Widgets
import com.siduri.app.zmanim.Cities
import com.siduri.app.zmanim.Place
import kotlinx.coroutines.launch
import java.util.TimeZone

val FONTS = listOf(
    "Frank Ruhl Libre" to "פרנק רוהל",
    "David Libre" to "דוד",
    "Noto Serif Hebrew" to "נוטו סריף",
    "Noto Sans Hebrew" to "נוטו (ללא תגיות)",
    "" to "גופן המערכת",
)

val TEXT_COLORS = listOf(
    0xFF000000.toInt(), 0xFF1B1B1B.toInt(), 0xFF3B2A14.toInt(), 0xFF0D2A4A.toInt(),
    0xFFFFFFFF.toInt(), 0xFFE8E6E3.toInt(), 0xFFF3E5C0.toInt(), 0xFFFFD27A.toInt(),
)
val INSTR_COLORS = listOf(
    0xFF6B5B3E.toInt(), 0xFF8A5A00.toInt(), 0xFF9E2B25.toInt(), 0xFF1F5F8B.toInt(),
    0xFF2E7D32.toInt(), 0xFF757575.toInt(), 0xFFB3A48A.toInt(), 0xFF7FB3D5.toInt(),
)

@Composable
fun SettingsScreen(
    settings: AppSettings,
    repo: SettingsRepo,
    onBack: () -> Unit,
    onRules: () -> Unit,
    onZmanim: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val s = settings
    fun save(block: (AppSettings) -> AppSettings) = scope.launch {
        repo.update(block)
        Widgets.updateAll(context)
    }
    var cityDialog by remember { mutableStateOf(false) }
    var fontDialog by remember { mutableStateOf(false) }

    val locPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) locate(context) { loc -> save { it.withLocation(loc) }; scope.launch { Scheduler.rescheduleAll(context) } }
        else Toast.makeText(context, "אין הרשאת מיקום", Toast.LENGTH_SHORT).show()
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column {
            TopBar("הגדרות", onBack)
            Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding()) {
                SectionHeader("תצוגה")
                ChoiceRow("ערכת נושא", listOf("system" to "מערכת", "light" to "בהיר", "dark" to "כהה"), s.theme) { v -> save { it.copy(theme = v) } }
                StepperRow("גודל גופן", "${s.fontSize}",
                    { save { it.copy(fontSize = (it.fontSize - 1).coerceAtLeast(12)) } },
                    { save { it.copy(fontSize = (it.fontSize + 1).coerceAtMost(60)) } })
                LinkRow("גופן", FONTS.firstOrNull { it.first == s.fontFamily }?.second ?: s.fontFamily) { fontDialog = true }
                ColorRow("צבע הטקסט", TEXT_COLORS, s.textColor) { v -> save { it.copy(textColor = v) } }
                ColorRow("צבע הנחיות והערות", INSTR_COLORS, s.instrColor) { v -> save { it.copy(instrColor = v) } }
                StepperRow("ריווח שורות", String.format("%.1f", s.lineHeight),
                    { save { it.copy(lineHeight = ((it.lineHeight - 0.1f) * 10).toInt().coerceAtLeast(10) / 10f) } },
                    { save { it.copy(lineHeight = ((it.lineHeight + 0.1f) * 10 + 0.5f).toInt().coerceAtMost(30) / 10f) } })
                StepperRow("שוליים", "${s.margin}",
                    { save { it.copy(margin = (it.margin - 2).coerceAtLeast(0)) } },
                    { save { it.copy(margin = (it.margin + 2).coerceAtMost(40)) } })
                ChoiceRow("יישור", listOf("right" to "לימין", "justify" to "לשני הצדדים"), s.align) { v -> save { it.copy(align = v) } }
                SwitchRow("ניקוד", s.nikud) { v -> save { it.copy(nikud = v) } }
                SwitchRow("טעמי המקרא", s.teamim && s.nikud, sub = "בפסוקים שיש בהם טעמים") { v -> save { it.copy(teamim = v) } }
                ChoiceRow("הצגת שם ה׳", listOf("yy" to "יְיָ", "yedovid" to "יְדֹוָד", "hashem" to "ה׳", "source" to "ככתוב"), s.divineName) { v ->
                    save { it.copy(divineName = v) }
                }
                SwitchRow("השארת המסך דלוק בזמן תפילה", s.keepScreenOn) { v -> save { it.copy(keepScreenOn = v) } }
                SwitchRow("דפדוף במקשי עוצמת הקול", s.volumeKeysPage) { v -> save { it.copy(volumeKeysPage = v) } }

                SectionHeader("תוכן")
                ChoiceRow("נוסח", listOf("ashkenaz" to "אשכנז", "sfard" to "ספרד", "edot_mizrach" to "עדות המזרח"), s.nusach) { v ->
                    save { it.copy(nusach = v) }
                }
                ChoiceRow("תפילה", listOf(true to "עם מניין", false to "ביחידות"), s.withMinyan) { v -> save { it.copy(withMinyan = v) } }
                SwitchRow("גלילה אוטומטית בפתיחת תפילה", s.autoScroll) { v -> save { it.copy(autoScroll = v) } }
                StepperRow("מהירות גלילה", "${s.scrollSpeed}",
                    { save { it.copy(scrollSpeed = (it.scrollSpeed - 1).coerceAtLeast(1)) } },
                    { save { it.copy(scrollSpeed = (it.scrollSpeed + 1).coerceAtMost(10)) } })

                SectionHeader("מיקום וזמנים")
                LinkRow("עיר", Place.from(s).name) { cityDialog = true }
                LinkRow("מיקום נוכחי (GPS)", "לחישוב זמנים מדויק לפי המכשיר") {
                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                        locate(context) { loc -> save { it.withLocation(loc) }; scope.launch { Scheduler.rescheduleAll(context) } }
                    } else locPermission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                }
                LinkRow("זמני היום ותזכורות", null, onZmanim)
                LinkRow("פתיחה אוטומטית לפי זמנים", "${s.rules.count { it.enabled }} כללים פעילים", onRules)

                SectionHeader("אודות")
                Text(
                    "טקסטי התפילה והמנוע ההלכתי: siduron_plugin (Y-PLONI) המבוסס על smart-siddur ו-@hebcal/core. " +
                        "זמני היום: KosherJava Zmanim (LGPL). גופנים: רישיון OFL.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }
    }

    if (cityDialog) {
        AlertDialog(
            onDismissRequest = { cityDialog = false },
            confirmButton = { TextButton(onClick = { cityDialog = false }) { Text("סגור") } },
            title = { Text("בחירת עיר") },
            text = {
                LazyColumn {
                    items(Cities.all) { c ->
                        Text(
                            c.name + if (c.id == s.cityId) "  ✓" else "",
                            modifier = Modifier.fillMaxWidth().clickable {
                                save { it.copy(cityId = c.id) }
                                scope.launch { Scheduler.rescheduleAll(context) }
                                cityDialog = false
                            }.padding(vertical = 9.dp),
                        )
                    }
                }
            },
        )
    }
    if (fontDialog) {
        AlertDialog(
            onDismissRequest = { fontDialog = false },
            confirmButton = { TextButton(onClick = { fontDialog = false }) { Text("סגור") } },
            title = { Text("גופן") },
            text = {
                Column {
                    FONTS.forEach { (id, name) ->
                        Text(
                            name + if (id == s.fontFamily) "  ✓" else "",
                            fontFamily = if (id.isEmpty()) FontFamily.Default else FontFamily.Serif,
                            modifier = Modifier.fillMaxWidth().clickable {
                                save { it.copy(fontFamily = id) }; fontDialog = false
                            }.padding(vertical = 10.dp),
                        )
                    }
                }
            },
        )
    }
}

private fun AppSettings.withLocation(l: Location) = copy(
    cityId = "gps", gpsLat = l.latitude, gpsLon = l.longitude,
    gpsElevation = if (l.hasAltitude()) l.altitude else 0.0, gpsTz = TimeZone.getDefault().id,
)

@SuppressLint("MissingPermission")
private fun locate(context: Context, onLocation: (Location) -> Unit) {
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    val last = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.PASSIVE_PROVIDER)
        .mapNotNull { p -> runCatching { lm.getLastKnownLocation(p) }.getOrNull() }
        .maxByOrNull { it.time }
    if (last != null && System.currentTimeMillis() - last.time < 6 * 3600_000L) {
        onLocation(last); Toast.makeText(context, "המיקום עודכן", Toast.LENGTH_SHORT).show(); return
    }
    val provider = when {
        lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
        lm.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
        else -> null
    }
    if (provider == null) {
        if (last != null) onLocation(last)
        Toast.makeText(context, if (last != null) "נעשה שימוש במיקום האחרון הידוע" else "שירותי המיקום כבויים", Toast.LENGTH_SHORT).show()
        return
    }
    Toast.makeText(context, "מאתר מיקום…", Toast.LENGTH_SHORT).show()
    LocationManagerCompat.getCurrentLocation(lm, provider, null as android.os.CancellationSignal?, ContextCompat.getMainExecutor(context)) { loc: Location? ->
        val l = loc ?: last
        if (l != null) { onLocation(l); Toast.makeText(context, "המיקום עודכן", Toast.LENGTH_SHORT).show() }
        else Toast.makeText(context, "לא ניתן לאתר מיקום", Toast.LENGTH_SHORT).show()
    }
}
