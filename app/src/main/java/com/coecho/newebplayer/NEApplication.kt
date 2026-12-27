package com.coecho.newebplayer

import android.app.Application

class NEApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        AppPrefs.applyTheme(this)
    }
}
