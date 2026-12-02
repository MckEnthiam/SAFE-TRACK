package com.safetrack.app

import android.app.Application
import com.safetrack.app.util.AppNotifications
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class SafeTrackApp : Application() {

    override fun onCreate() {
        super.onCreate()
        AppNotifications.createChannels(this)
    }
}
