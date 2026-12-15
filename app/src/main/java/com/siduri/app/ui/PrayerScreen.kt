package com.siduri.app.ui

import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.siduri.app.MainActivity
import com.siduri.app.Screen
import com.siduri.app.data.AppSettings
import com.siduri.app.data.SettingsRepo
import com.siduri.app.prayer.DayModel
import kotlinx.coroutines.launch

@Composable
fun PrayerScreen(
    activity: MainActivity,
    settings: AppSettings,
    screen: Screen.Reader,
    repo: SettingsRepo,
    onBack: () -> Unit,
) {
    val reader = activity.reader
    val scope = rememberCoroutineScope()
    // Overrides from an auto-open rule hold for this visit; a change made here clears that override.
    var overrides by remember(screen) { mutableStateOf(screen.overrides) }
    val eff = overrides.apply(settings)
    val dark = isDark(eff.theme)
    val colors = readerColors(eff, dark)

    var title by remember(screen) { mutableStateOf(screen.prayer.title) }
    var nav by remember(screen) { mutableStateOf<List<NavItem>>(emptyList()) }
    var menu by remember(screen) { mutableStateOf(false) }
    var showNav by remember(screen) { mutableStateOf(false) }
    var auto by remember(screen) { mutableStateOf(false) }

    // Open the prayer once per visit.
    LaunchedEffect(screen) {
        val day = DayModel.compute(settings)
        if (day.restDay || day.isForbidden(screen.prayer)) { onBack(); return@LaunchedEffect }
        reader.view.setBackgroundColor(colors.bg)
        reader.open(openJson(eff, colors, screen.prayer, day.dateFor(screen.prayer), day.place.israel, eff.autoScroll))
    }
    LaunchedEffect(eff.fontSize, eff.fontFamily, eff.lineHeight, eff.align, eff.nikud, eff.teamim,
        eff.divineName, eff.margin, eff.scrollSpeed, colors) {
        reader.view.setBackgroundColor(colors.bg)
        reader.setDisplay(displayJson(eff, colors))
    }

    DisposableEffect(screen) {
        reader.listener = object : ReaderBridge.Listener {
            override fun onReady() {}
            override fun onLoaded(t: String, n: List<NavItem>) {
                if (t.isNotBlank()) title = t
                nav = n
            }
            override fun onError(message: String) {}
            override fun onTapCenter() { menu = !menu }
            override fun onAutoscroll(on: Boolean) { auto = on }
        }
        onDispose {
            reader.listener = null
            reader.autoscroll(false)
        }
    }

    DisposableEffect(eff.keepScreenOn) {
        activity.setReaderWindow(true, eff.keepScreenOn)
        onDispose { activity.setReaderWindow(false, false) }
    }

    // Hardware keys: volume = page, D-pad center / menu = toolbar, D-pad = scroll (RTL: left = forward).
    DisposableEffect(eff.volumeKeysPage, menu) {
        activity.readerKeys = handler@{ e ->
            if (menu && e.keyCode != KeyEvent.KEYCODE_MENU) return@handler false
            val down = e.action == KeyEvent.ACTION_DOWN
            when (e.keyCode) {
                KeyEvent.KEYCODE_VOLUME_DOWN -> if (eff.volumeKeysPage) { if (down) reader.page(1); true } else false
                KeyEvent.KEYCODE_VOLUME_UP -> if (eff.volumeKeysPage) { if (down) reader.page(-1); true } else false
                KeyEvent.KEYCODE_DPAD_DOWN -> { if (down) reader.scrollBy(eff.fontSize * 4); true }
                KeyEvent.KEYCODE_DPAD_UP -> { if (down) reader.scrollBy(-eff.fontSize * 4); true }
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_PAGE_DOWN -> { if (down) reader.page(1); true }
                KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_PAGE_UP -> { if (down) reader.page(-1); true }
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_MENU -> {
                    if (down && e.repeatCount == 0) menu = !menu; true
                }
                KeyEvent.KEYCODE_STAR -> { if (down) reader.toggleAutoscroll(); true }
                else -> false
            }
        }
        onDispose { activity.readerKeys = null }
    }

    fun save(block: (AppSettings) -> AppSettings) { scope.launch { repo.update(block) } }

    Box(Modifier.fillMaxSize().background(Color(colors.bg))) {
        AndroidView(
            factory = { reader.detach(); reader.view },
            modifier = Modifier.fillMaxSize(),
            onRelease = { reader.detach() },
        )
        if (menu) {
            ReaderToolbar(
                title = title,
                auto = auto,
                fontSize = eff.fontSize,
                speed = eff.scrollSpeed,
                dark = dark,
                hasNav = nav.isNotEmpty(),
                onBack = onBack,
                onNav = { showNav = true },
                onFont = { d ->
                    val v = (eff.fontSize + d).coerceIn(12, 60)
                    overrides = overrides.copy(fontSize = null)
                    save { it.copy(fontSize = v) }
                },
                onTheme = {
                    val v = if (dark) "light" else "dark"
                    overrides = overrides.copy(theme = null)
                    save { it.copy(theme = v) }
                },
                onAuto = { reader.toggleAutoscroll(); menu = false },
                onSpeed = { d ->
                    val v = (eff.scrollSpeed + d).coerceIn(1, 10)
                    reader.setSpeed(v)
                    save { it.copy(scrollSpeed = v) }
                },
                onClose = { menu = false },
            )
        }
        if (showNav) {
            AlertDialog(
                onDismissRequest = { showNav = false },
                confirmButton = { TextButton(onClick = { showNav = false }) { Text("סגור") } },
                title = { Text("מעבר לקטע") },
                text = {
                    LazyColumn {
                        itemsIndexed(nav) { _, n ->
                            Text(
                                n.label,
                                modifier = Modifier.fillMaxWidth().clickable {
                                    reader.jump(n.anchor); showNav = false; menu = false
                                }.padding(vertical = 8.dp),
                            )
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun ReaderToolbar(
    title: String,
    auto: Boolean,
    fontSize: Int,
    speed: Int,
    dark: Boolean,
    hasNav: Boolean,
    onBack: () -> Unit,
    onNav: () -> Unit,
    onFont: (Int) -> Unit,
    onTheme: () -> Unit,
    onAuto: () -> Unit,
    onSpeed: (Int) -> Unit,
    onClose: () -> Unit,
) {
    val bar = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.97f)
    Box(Modifier.fillMaxSize()) {
        // tap outside the bars closes them
        Box(Modifier.fillMaxSize().clickable(onClick = onClose))
        Surface(color = bar, modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "חזרה") }
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f))
                if (hasNav) IconButton(onClick = onNav) { Icon(Icons.AutoMirrored.Filled.List, contentDescription = "קטעים") }
            }
        }
        Surface(color = bar, modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter)) {
            Column(Modifier.padding(vertical = 2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    ToolButton("א−", Modifier.weight(1f)) { onFont(-2) }
                    Text("$fontSize", textAlign = TextAlign.Center, modifier = Modifier.weight(0.6f), fontSize = 13.sp)
                    ToolButton("א+", Modifier.weight(1f)) { onFont(2) }
                    ToolButton(if (dark) "☀" else "☾", Modifier.weight(1f), onTheme)
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    ToolButton(if (auto) "❚❚ עצור" else "▶ גלילה", Modifier.weight(1.6f), onAuto)
                    ToolButton("−", Modifier.weight(0.8f)) { onSpeed(-1) }
                    Text("מהירות $speed", textAlign = TextAlign.Center, modifier = Modifier.weight(1.2f), fontSize = 13.sp)
                    ToolButton("+", Modifier.weight(0.8f)) { onSpeed(1) }
                }
            }
        }
    }
}

@Composable
private fun ToolButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.heightIn(min = 44.dp).clickable(onClick = onClick).padding(4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1)
    }
}
