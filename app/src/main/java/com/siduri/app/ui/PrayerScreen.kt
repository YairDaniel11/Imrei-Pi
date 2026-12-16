package com.siduri.app.ui

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.TextDecrease
import androidx.compose.material.icons.filled.TextIncrease
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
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
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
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
    var section by remember(screen) { mutableStateOf("") }
    var sectionAnchor by remember(screen) { mutableStateOf("") }
    var menu by remember(screen) { mutableStateOf(false) }
    var showNav by remember(screen) { mutableStateOf(false) }
    var auto by remember(screen) { mutableStateOf(false) }

    LaunchedEffect(screen) {
        val day = DayModel.compute(settings)
        if (day.restDay || day.isForbidden(screen.prayer)) { onBack(); return@LaunchedEffect }
        reader.view.setBackgroundColor(colors.bg)
        reader.open(openJson(eff, colors, screen.prayer, day.dateFor(screen.prayer), day.place.israel, eff.autoScroll, overrides.section))
    }
    LaunchedEffect(eff.fontSize, eff.fontFamily, eff.fontFile, eff.lineHeight, eff.align, eff.nikud, eff.teamim,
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
            override fun onSection(anchor: String, label: String) { sectionAnchor = anchor; section = label }
        }
        onDispose {
            reader.listener = null
            reader.autoscroll(false)
        }
    }

    DisposableEffect(eff.keepScreenOn, eff.fullScreen) {
        activity.setReaderWindow(true, eff.keepScreenOn, eff.fullScreen)
        onDispose { activity.setReaderWindow(false, false, false) }
    }

    fun setSpeedAndRun(level: Int) {
        reader.setSpeed(level)
        reader.autoscroll(true)
        scope.launch { repo.update { it.copy(scrollSpeed = level) } }
    }

    // Hardware keys. The "מקשים" section in settings shows this map to the user.
    DisposableEffect(eff, menu, showNav) {
        activity.readerKeys = handler@{ e ->
            if (menu && !showNav && (e.keyCode == KeyEvent.KEYCODE_STAR || e.keyCode == KeyEvent.KEYCODE_POUND ||
                    e.keyCode == KeyEvent.KEYCODE_0)) {
                // on keypad phones any of these also closes the toolbar
                if (e.action == KeyEvent.ACTION_UP) menu = false
                return@handler true
            }
            if ((menu || showNav) && e.keyCode !in setOf(KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN)) {
                return@handler false
            }
            val down = e.action == KeyEvent.ACTION_DOWN
            val digit = e.keyCode - KeyEvent.KEYCODE_0
            when {
                e.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN -> if (eff.volumeKeysPage) { if (down) reader.page(1); true } else false
                e.keyCode == KeyEvent.KEYCODE_VOLUME_UP -> if (eff.volumeKeysPage) { if (down) reader.page(-1); true } else false
                e.keyCode == KeyEvent.KEYCODE_DPAD_DOWN -> { if (down) reader.scrollLines(eff.keyScrollLines); true }
                e.keyCode == KeyEvent.KEYCODE_DPAD_UP -> { if (down) reader.scrollLines(-eff.keyScrollLines); true }
                e.keyCode == KeyEvent.KEYCODE_DPAD_LEFT || e.keyCode == KeyEvent.KEYCODE_PAGE_DOWN -> { if (down) reader.page(1); true }
                e.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT || e.keyCode == KeyEvent.KEYCODE_PAGE_UP -> { if (down) reader.page(-1); true }
                e.keyCode == KeyEvent.KEYCODE_DPAD_CENTER || e.keyCode == KeyEvent.KEYCODE_ENTER || e.keyCode == KeyEvent.KEYCODE_MENU -> {
                    if (down && e.repeatCount == 0) menu = !menu; true
                }
                e.keyCode == KeyEvent.KEYCODE_STAR -> { if (down && e.repeatCount == 0) reader.toggleAutoscroll(); true }
                // # = next heading; hold = previous heading
                e.keyCode == KeyEvent.KEYCODE_POUND -> {
                    if (down && e.repeatCount == 1) reader.heading(-1)
                    if (!down && e.eventTime - e.downTime < 400) reader.heading(1)
                    true
                }
                digit in 0..9 && eff.digitSpeedKeys -> {
                    if (down && e.repeatCount == 0) { if (digit == 0) reader.autoscroll(false) else setSpeedAndRun(digit) }
                    true
                }
                digit in 0..9 -> {
                    // without speed keys: 2/8 headings, 4/6 pages (RTL: 4 = forward)
                    if (down) when (digit) {
                        2 -> reader.heading(-1)
                        8 -> reader.heading(1)
                        4 -> reader.page(1)
                        6 -> reader.page(-1)
                    }
                    digit in setOf(2, 4, 6, 8)
                }
                else -> false
            }
        }
        onDispose { activity.readerKeys = null }
    }

    fun save(block: (AppSettings) -> AppSettings) { scope.launch { repo.update(block) } }

    // Back (or the phone's back key) closes the toolbar before leaving the prayer.
    BackHandler(enabled = menu && !showNav) { menu = false }

    Box(Modifier.fillMaxSize().background(Color(colors.bg))) {
        AndroidView(
            factory = { reader.detach(); reader.view },
            modifier = Modifier.fillMaxSize().let { if (eff.fullScreen) it else it.statusBarsPadding().navigationBarsPadding() },
            onRelease = { reader.detach() },
        )
        if (eff.fullScreen && eff.clock && !menu) Clock(colors.instr)
        if (menu) {
            ReaderToolbar(
                title = title,
                section = section,
                auto = auto,
                fontSize = eff.fontSize,
                speed = eff.scrollSpeed,
                dark = dark,
                hasNav = nav.isNotEmpty(),
                onBack = onBack,
                onNav = { showNav = true },
                onHeading = { reader.heading(it) },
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
            val current = nav.indexOfFirst { it.anchor == sectionAnchor }
            val listState = rememberLazyListState(initialFirstVisibleItemIndex = (current - 2).coerceAtLeast(0))
            AlertDialog(
                onDismissRequest = { showNav = false },
                confirmButton = { TextButton(onClick = { showNav = false }) { Text("סגירה") } },
                title = { Text("מעבר לקטע") },
                text = {
                    LazyColumn(state = listState) {
                        itemsIndexed(nav) { i, n ->
                            val sel = i == current
                            Surface(
                                color = if (sel) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth().clickable {
                                    reader.jump(n.anchor); showNav = false; menu = false
                                },
                            ) {
                                Text(n.label, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp))
                            }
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
    section: String,
    auto: Boolean,
    fontSize: Int,
    speed: Int,
    dark: Boolean,
    hasNav: Boolean,
    onBack: () -> Unit,
    onNav: () -> Unit,
    onHeading: (Int) -> Unit,
    onFont: (Int) -> Unit,
    onTheme: () -> Unit,
    onAuto: () -> Unit,
    onSpeed: (Int) -> Unit,
    onClose: () -> Unit,
) {
    val bar = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.98f)
    val closeFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { closeFocus.requestFocus() } }
    Box(Modifier.fillMaxSize()) {
        // tapping outside the bars closes them
        Box(Modifier.fillMaxSize().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClose))
        Surface(color = bar, shadowElevation = 4.dp, modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter)) {
            Column(Modifier.statusBarsPadding()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "חזרה") }
                    Column(Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (section.isNotBlank()) {
                            Text(section, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    IconButton(onClick = onTheme) {
                        Icon(if (dark) Icons.Filled.LightMode else Icons.Filled.DarkMode, contentDescription = "בהיר/כהה")
                    }
                    // gets focus when the toolbar opens, so OK on a keypad closes it again
                    IconButton(onClick = onClose, modifier = Modifier.focusRequester(closeFocus)) {
                        Icon(Icons.Filled.Close, contentDescription = "סגירת הסרגל")
                    }
                }
                if (hasNav) {
                    // navigation between headings
                    Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        FilledTonalIconButton(onClick = { onHeading(-1) }) { Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "כותרת קודמת") }
                        Spacer(Modifier.width(6.dp))
                        FilledTonalButton(onClick = onNav, modifier = Modifier.weight(1f).heightIn(min = 40.dp)) {
                            Icon(Icons.AutoMirrored.Filled.FormatListBulleted, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("קטעים", maxLines = 1)
                        }
                        Spacer(Modifier.width(6.dp))
                        FilledTonalIconButton(onClick = { onHeading(1) }) { Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "כותרת הבאה") }
                    }
                }
            }
        }
        Surface(color = bar, shadowElevation = 4.dp, modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter)) {
            Row(
                Modifier.navigationBarsPadding().padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { onFont(-2) }) { Icon(Icons.Filled.TextDecrease, contentDescription = "הקטנת גופן") }
                Text("$fontSize", fontSize = 13.sp)
                IconButton(onClick = { onFont(2) }) { Icon(Icons.Filled.TextIncrease, contentDescription = "הגדלת גופן") }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { onSpeed(-1) }) { Text("−", fontSize = 20.sp, fontWeight = FontWeight.Bold) }
                Text("$speed", fontSize = 13.sp)
                IconButton(onClick = { onSpeed(1) }) { Text("+", fontSize = 20.sp, fontWeight = FontWeight.Bold) }
                FilledTonalIconButton(onClick = onAuto) {
                    Icon(if (auto) Icons.Filled.Pause else Icons.Filled.PlayArrow, contentDescription = "גלילה אוטומטית")
                }
            }
        }
    }
}

/** A small clock in the top-left corner, shown in full screen (the status bar is hidden). */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.Clock(color: Int) {
    var now by remember { mutableStateOf(java.util.Date()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = java.util.Date()
            kotlinx.coroutines.delay(60_000L - System.currentTimeMillis() % 60_000L + 50)
        }
    }
    val text = remember(now) { java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(now) }
    Text(
        text,
        color = Color(color).copy(alpha = 0.85f),
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.align(AbsoluteAlignment.TopLeft).padding(horizontal = 4.dp, vertical = 1.dp),
    )
}
