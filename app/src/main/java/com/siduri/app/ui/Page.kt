package com.siduri.app.ui

import android.view.KeyEvent
import android.view.View
import com.siduri.app.MainActivity
import com.siduri.app.data.Prefs

/** One screen of the app. The activity keeps a stack of them and shows the top one. */
abstract class Page(val act: MainActivity) {
    val ui: Ui get() = act.ui
    val p: Prefs get() = act.prefs

    /** Builds the page's views (called again after every change of settings or theme). */
    abstract fun build(): View

    /** Keys before the focused view gets them. True = handled. */
    open fun onKey(e: KeyEvent): Boolean = false

    /** Back: true if the page handled it. */
    open fun onBack(): Boolean = false

    open fun onShown() {}
    open fun onHidden() {}
    open fun onPause() {}
    open fun onResume() {}

    fun back() = act.pop()
}
