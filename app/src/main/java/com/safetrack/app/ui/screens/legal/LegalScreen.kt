package com.safetrack.app.ui.screens.legal

import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import com.safetrack.app.R
import com.safetrack.app.ui.components.SafeTrackTopBar

@Composable
fun LegalScreen(
    type: String, // "cgu" or "confidentialite"
    onBack: () -> Unit
) {
    val title = if (type == "cgu") {
        stringResource(R.string.cgu)
    } else {
        stringResource(R.string.confidentialite)
    }

    val htmlContent = if (type == "cgu") {
        """
        <html>
        <head><meta name="viewport" content="width=device-width, initial-scale=1"></head>
        <body style="font-family:sans-serif; padding:16px; line-height:1.5;">
            <h2>Conditions Générales d'Utilisation</h2>
            <p>SafeTrack est une solution d'assistance et de sécurité personnelle. En utilisant cette application, vous acceptez l'ensemble des conditions d'utilisation relatives aux services de géolocalisation et d'alerte d'urgence.</p>
        </body>
        </html>
        """.trimIndent()
    } else {
        """
        <html>
        <head><meta name="viewport" content="width=device-width, initial-scale=1"></head>
        <body style="font-family:sans-serif; padding:16px; line-height:1.5;">
            <h2>Politique de Confidentialité</h2>
            <p>SafeTrack respecte la confidentialité de vos données personnelles et se conforme scrupuleusement au Règlement Général sur la Protection des Données (RGPD). Vos données de position et enregistrements ne sont transmis qu'en cas de déclenchement explicite d'une alerte ou avec votre consentement actif.</p>
        </body>
        </html>
        """.trimIndent()
    }

    Scaffold(
        topBar = {
            SafeTrackTopBar(
                title = title,
                onBackClick = onBack
            )
        }
    ) { paddingValues ->
        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    webViewClient = WebViewClient()
                    loadDataWithBaseURL(null, htmlContent, "text/html", "UTF-8", null)
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        )
    }
}
