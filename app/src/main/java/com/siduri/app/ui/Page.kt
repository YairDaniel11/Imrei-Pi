package com.siduri.app.ui

import android.view.KeyEvent
import android.view.View
import com.siduri.app.MainActivity
import com.siduri.app.data.AppSettings

/** One screen of the app. The activity keeps a stack of them and shows the top one. */
abstract class Page(val act: MainActivity) {
    val ui: Ui get() = act.ui
    val s: AppSettings get() = act.settings

    /** Builds the page's views from the current settings (called again after every change). */
    abstract fun build(): View

    /** Keys before the focused view gets them. True = handled. */
    open fun onKey(e: KeyEvent): Boolean = false

    /** Back: true if the page handled it (closed a bar, etc.). */
    open fun onBack(): Boolean = false

    open fun onShown() {}
    open fun onHidden() {}

    /** The settings changed. Most pages simply rebuild. */
    open fun onSettingsChanged() = act.rebuild(this)

    fun save(block: (AppSettings) -> AppSettings) = act.repo.update(block)
    fun back() = act.pop()
}
