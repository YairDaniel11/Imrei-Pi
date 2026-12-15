package com.siduri.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.siduri.app.data.AppSettings
import com.siduri.app.prayer.DayModel
import com.siduri.app.prayer.Prayer
import com.siduri.app.prayer.orderedPrayers
import com.siduri.app.zmanim.ZmanKey
import com.siduri.app.zmanim.ZmanimCalc
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@Composable
fun HomeScreen(
    settings: AppSettings,
    onOpen: (Prayer) -> Unit,
    onSettings: () -> Unit,
    onZmanim: () -> Unit,
) {
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); now = Date() } }
    val day = remember(settings, now.time / 60_000) { DayModel.compute(settings, now) }
    val prayers = remember(day, settings.nusach) { orderedPrayers(settings, day) }
    val next = remember(day, now.time / 60_000) { nextZman(day, now) }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.statusBarsPadding().navigationBarsPadding()) {
            // Compact header: Hebrew date, day info, next zman, two actions.
            Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = 2.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(day.hebrewDate, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val sub = listOfNotNull(day.dayInfo.takeIf { it.isNotBlank() }, next).joinToString(" · ")
                    if (sub.isNotBlank()) {
                        Text(sub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                IconButton(onClick = onZmanim) { Icon(Icons.Filled.DateRange, contentDescription = "זמני היום") }
                IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, contentDescription = "הגדרות") }
            }
            LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(0.dp)) {
                if (prayers.isEmpty()) {
                    item { RestDayCard(day) }
                    return@LazyColumn
                }
                item {
                    val first = prayers.first()
                    CurrentCard(first, onOpen)
                }
                var lastGroup = ""
                val rest = prayers.drop(1)
                rest.forEachIndexed { i, p ->
                    if (p.group != lastGroup && (i == 0 || p.group != rest[i - 1].group)) {
                        val g = p.group
                        item(key = "h_$g$i") { GroupHeader(g) }
                    }
                    lastGroup = p.group
                    item(key = p.id) { PrayerRow(p, onOpen) }
                }
                item { Spacer(Modifier.heightIn(min = 16.dp)) }
            }
        }
    }
}

@Composable
private fun CurrentCard(p: Prayer, onOpen: (Prayer) -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp).clickable { onOpen(p) },
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("עכשיו", style = MaterialTheme.typography.labelSmall)
                Text(p.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            Text("◂", style = MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
private fun RestDayCard(day: DayModel) {
    Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(if (day.dayDate.dayOfWeek == java.time.DayOfWeek.SATURDAY) "שבת שלום" else "חג שמח", style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold)
        Text("בשבת ויום טוב האפליקציה אינה מציגה תפילות.", style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun GroupHeader(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 12.dp, vertical = 3.dp),
    )
}

@Composable
private fun PrayerRow(p: Prayer, onOpen: (Prayer) -> Unit) {
    Column {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable { onOpen(p) }.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(p.title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(4.dp))
        }
        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.surfaceVariant)
    }
}

private fun nextZman(day: DayModel, now: Date): String? {
    val keys = setOf(
        ZmanKey.ALOS, ZmanKey.SUNRISE, ZmanKey.SOF_SHMA_GRA, ZmanKey.SOF_TFILA_GRA, ZmanKey.CHATZOS,
        ZmanKey.MINCHA_GEDOLA, ZmanKey.PLAG, ZmanKey.CANDLES, ZmanKey.SUNSET, ZmanKey.TZEIT,
    )
    val list = ZmanimCalc.zmanim(day.civilToday, day.place) + ZmanimCalc.zmanim(day.civilToday.plusDays(1), day.place)
    val z = list.filter { it.key in keys && it.time.after(now) }.minByOrNull { it.time } ?: return null
    val f = SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = TimeZone.getTimeZone(day.place.tz) }
    return "${z.key.label} ${f.format(z.time)}"
}
