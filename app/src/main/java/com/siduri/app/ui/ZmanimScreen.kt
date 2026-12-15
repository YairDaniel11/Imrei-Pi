package com.siduri.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.siduri.app.data.AppSettings
import com.siduri.app.data.Reminder
import com.siduri.app.data.SettingsRepo
import com.siduri.app.reminders.Scheduler
import com.siduri.app.zmanim.Place
import com.siduri.app.zmanim.ZmanKey
import com.siduri.app.zmanim.ZmanimCalc
import com.siduri.app.zmanim.todayAt
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@Composable
fun ZmanimScreen(settings: AppSettings, repo: SettingsRepo, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val place = Place.from(settings)
    var offset by remember { mutableStateOf(0L) }
    val date = todayAt(place).plusDays(offset)
    val list = remember(place, date) { ZmanimCalc.zmanim(date, place) }
    val fmt = remember(place) { SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = TimeZone.getTimeZone(place.tz) } }
    val now = Date()
    var editing by remember { mutableStateOf<Reminder?>(null) }

    fun saveReminders(block: (List<Reminder>) -> List<Reminder>) = scope.launch {
        repo.update { it.copy(reminders = block(it.reminders)) }
        Scheduler.rescheduleAll(context)
    }
    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    fun ensureNotifications() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column {
            TopBar("זמני היום · ${place.name}", onBack)
            LazyColumn(Modifier.navigationBarsPadding()) {
                item {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { offset-- }) { Text("▸ אתמול") }
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(ZmanimCalc.hebrewDate(date, place.israel), fontWeight = FontWeight.Bold)
                            Text("$date".split("-").reversed().joinToString("/"), fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = { offset++ }) { Text("מחר ◂") }
                    }
                    Divider()
                }
                items(list) { z ->
                    val past = offset == 0L && z.time.before(now)
                    Row(Modifier.fillMaxWidth().heightIn(min = 36.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(z.key.label, modifier = Modifier.weight(1f),
                            color = if (past) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                        Text(fmt.format(z.time), fontWeight = FontWeight.Bold,
                            color = if (past) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                    }
                    Divider()
                }
                item { SectionHeader("תזכורות") }
                items(settings.reminders, key = { it.id }) { r ->
                    val key = runCatching { ZmanKey.valueOf(r.zman) }.getOrNull()
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 46.dp).clickable { editing = r }.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(key?.label ?: r.zman)
                            Text("${r.minutesBefore} דקות לפני", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = r.enabled, onCheckedChange = { on ->
                            if (on) ensureNotifications()
                            saveReminders { l -> l.map { if (it.id == r.id) it.copy(enabled = on) else it } }
                        })
                    }
                    Divider()
                }
                item {
                    TextButton(onClick = {
                        editing = Reminder("r" + System.currentTimeMillis(), ZmanKey.SUNSET.name, 15, true)
                    }, modifier = Modifier.padding(8.dp)) { Text("+ הוספת תזכורת") }
                }
            }
        }
    }

    editing?.let { r ->
        ReminderDialog(
            initial = r,
            isNew = settings.reminders.none { it.id == r.id },
            onDismiss = { editing = null },
            onDelete = { saveReminders { l -> l.filterNot { it.id == r.id } }; editing = null },
            onSave = { nr ->
                if (nr.enabled) ensureNotifications()
                saveReminders { l -> if (l.any { it.id == nr.id }) l.map { if (it.id == nr.id) nr else it } else l + nr }
                editing = null
            },
        )
    }
}

@Composable
private fun ReminderDialog(
    initial: Reminder,
    isNew: Boolean,
    onDismiss: () -> Unit,
    onDelete: () -> Unit,
    onSave: (Reminder) -> Unit,
) {
    var zman by remember { mutableStateOf(runCatching { ZmanKey.valueOf(initial.zman) }.getOrDefault(ZmanKey.SUNSET)) }
    var minutes by remember { mutableStateOf(initial.minutesBefore) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "תזכורת חדשה" else "עריכת תזכורת") },
        text = {
            Column {
                StepperRow("דקות לפני", "$minutes", { minutes = (minutes - 5).coerceAtLeast(0) }, { minutes = (minutes + 5).coerceAtMost(180) })
                Text("לפני:", modifier = Modifier.padding(top = 6.dp))
                LazyColumn(Modifier.heightIn(max = 220.dp)) {
                    items(ZmanKey.entries.toList()) { k ->
                        Text(
                            k.label + if (k == zman) "  ✓" else "",
                            fontWeight = if (k == zman) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.fillMaxWidth().clickable { zman = k }.padding(vertical = 7.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(initial.copy(zman = zman.name, minutesBefore = minutes, enabled = true)) }) { Text("שמירה") }
        },
        dismissButton = {
            Row {
                if (!isNew) TextButton(onClick = onDelete) { Text("מחיקה") }
                TextButton(onClick = onDismiss) { Text("ביטול") }
            }
        },
    )
}
