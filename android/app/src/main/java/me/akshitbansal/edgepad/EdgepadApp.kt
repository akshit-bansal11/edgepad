package me.akshitbansal.edgepad

import android.app.Application

/** Only so [CrashLog] is in place before any activity, service or widget of this process runs. */
class EdgepadApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
    }
}
