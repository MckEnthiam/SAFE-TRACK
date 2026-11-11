package com.safetrack.app

import android.app.Application
import android.content.Context
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import dagger.hilt.android.HiltAndroidApp
import org.osmdroid.config.Configuration as OsmConfiguration
import javax.inject.Inject

@HiltAndroidApp
class SafeTrackApp : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    override val workManagerConfiguration: Configuration
        get() {
            val builder = Configuration.Builder()
            if (::workerFactory.isInitialized) {
                builder.setWorkerFactory(workerFactory)
            }
            return builder.build()
        }

    override fun onCreate() {
        super.onCreate()
        // Initialize osmdroid configuration
        try {
            OsmConfiguration.getInstance().load(
                this,
                getSharedPreferences("osmdroid", Context.MODE_PRIVATE)
            )
            OsmConfiguration.getInstance().userAgentValue = "SafeTrack/1.0"
        } catch (_: Exception) {}
    }
}
