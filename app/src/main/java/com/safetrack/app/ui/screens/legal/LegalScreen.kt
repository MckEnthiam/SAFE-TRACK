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
            <p>SafeTrack respecte la confidentialité de vos données personnelles (RGPD).</p>
            <h3>Où sont vos données ?</h3>
            <p>Uniquement sur votre téléphone. Le compte, les contacts, l'historique et les positions sont enregistrés dans une base chiffrée (SQLCipher, AES-256). Les enregistrements audio sont chiffrés en AES-256-GCM avec une clé conservée dans l'Android Keystore. Aucun serveur SafeTrack ne reçoit vos données.</p>
            <h3>Qui reçoit quoi ?</h3>
            <p>Lors d'une alerte, seuls les contacts de confiance que vous avez choisis reçoivent un SMS, selon les droits que vous leur avez accordés (alerte, position, information sur les preuves). Les preuves ne sortent du téléphone que si vous exportez vous-même le dossier ; chaque export est consigné dans le journal d'audit.</p>
            <h3>Vos droits</h3>
            <p>Vous pouvez exporter vos données (Profil &gt; Exporter mes données) et supprimer définitivement votre compte et toutes vos données à tout moment.</p>
            <p>Seuls les fonds de carte OpenStreetMap sont téléchargés depuis Internet ; aucune donnée personnelle n'est transmise à cette occasion.</p>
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
