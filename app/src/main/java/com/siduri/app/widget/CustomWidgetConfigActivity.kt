package com.siduri.app.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.lifecycle.lifecycleScope
import com.siduri.app.ui.Divider
import com.siduri.app.ui.SiduriTheme
import kotlinx.coroutines.launch

/** Shown when the "prayer of your choice" widget is added: pick the prayer it opens. */
class CustomWidgetConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val widgetId = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }

        val settings = com.siduri.app.data.SettingsRepo(this).getBlocking()
        setContent {
            SiduriTheme("system", settings.uiColor) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Column(Modifier.systemBarsPadding()) {
                        Text("איזו תפילה יפתח הווידג'ט?", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(12.dp))
                        LazyColumn {
                            items(com.siduri.app.prayer.allPrayers(settings)) { p ->
                                Text(p.title, modifier = Modifier.fillMaxWidth().clickable { pick(widgetId, p.id) }.padding(horizontal = 14.dp, vertical = 11.dp))
                                Divider()
                            }
                        }
                    }
                }
            }
        }
    }

    private fun pick(widgetId: Int, prayerId: String) {
        lifecycleScope.launch {
            val glanceId = GlanceAppWidgetManager(this@CustomWidgetConfigActivity).getGlanceIdBy(widgetId)
            updateAppWidgetState(this@CustomWidgetConfigActivity, glanceId) { it[CustomPrayerWidget.PRAYER_KEY] = prayerId }
            CustomPrayerWidget().update(this@CustomWidgetConfigActivity, glanceId)
            setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
            finish()
        }
    }
}
