package com.siduri.app

import android.app.Application
import com.siduri.app.reminders.Scheduler
import kotlin.concurrent.thread

class SiduriApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
        com.siduri.app.prayer.Tehillim.init(this)
        // reads settings from disk, so keep it off the main thread
        thread(name = "channels") { runCatching { Scheduler.ensureChannel(this) } }
    }
}
