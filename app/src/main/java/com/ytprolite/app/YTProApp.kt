package com.ytprolite.app

import android.app.Application
import com.ytprolite.app.notify.NotificationHelper

class YTProApp : Application() {
    override fun onCreate() {
        super.onCreate()
        NotificationHelper.createChannels(this)
    }
}
