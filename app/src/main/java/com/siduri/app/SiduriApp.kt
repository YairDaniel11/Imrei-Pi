package com.siduri.app

import android.app.Application
import com.siduri.app.reminders.Scheduler

class SiduriApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Scheduler.ensureChannel(this)
    }
}
