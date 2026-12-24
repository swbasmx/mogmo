package com.swbasmx.mogmo

import android.app.Application
import com.swbasmx.mogmo.data.AppSettings
import com.swbasmx.mogmo.util.ThemeManager

class MogmoApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppSettings.init(this)
        ThemeManager.applyNightMode(this)
    }
}
