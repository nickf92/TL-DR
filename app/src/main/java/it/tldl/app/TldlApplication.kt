package it.tldl.app

import android.app.Application

class TldlApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
        ShareShortcuts.publish(this)
    }
}
