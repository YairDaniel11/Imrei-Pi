package com.siduri.app.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.FrameLayout
import com.siduri.app.data.SettingsRepo
import com.siduri.app.prayer.allPrayers
import com.siduri.app.ui.Themes
import com.siduri.app.ui.Ui

/** Shown when the "prayer of your choice" widget is added: pick the prayer it opens. */
class CustomWidgetConfigActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val widgetId = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }

        val s = SettingsRepo(this).get()
        val t = Themes.resolve(s.theme, false, false)
        val ui = Ui(this, t, Themes.accent(t, s.uiColor))
        val (frame, col) = ui.page("איזו תפילה יפתח הווידג'ט?", null, onBack = { finish() })
        allPrayers(s).forEach { p ->
            with(ui) { col.add(row(p.title, null, null, "w:${p.id}") { pick(widgetId, p.id) }, bottom = 3) }
        }
        val root = FrameLayout(this).apply { layoutDirection = View.LAYOUT_DIRECTION_RTL }
        root.addView(frame)
        setContentView(root)
    }

    private fun pick(widgetId: Int, prayerId: String) {
        Widgets.setPrayer(this, widgetId, prayerId)
        Widgets.updateAll(this)
        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        finish()
    }
}
