package com.safetrack.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.safetrack.app.ui.navigation.SafeTrackNavHost
import com.safetrack.app.ui.theme.SafeTrackTheme
import com.safetrack.app.service.ProtectionManager
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var protectionManager: ProtectionManager

    override fun onResume() {
        super.onResume()
        // Relance l'alerte en cours ou la protection si le système les avait arrêtées
        protectionManager.onAppVisible()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SafeTrackTheme {
                SafeTrackNavHost()
            }
        }
    }
}
