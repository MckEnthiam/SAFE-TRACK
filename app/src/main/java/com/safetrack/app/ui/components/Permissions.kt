package com.safetrack.app.ui.components

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.safetrack.app.util.PermissionHelper

object SafeTrackPermissions {
    val location = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
    const val audio = Manifest.permission.RECORD_AUDIO
    const val sms = Manifest.permission.SEND_SMS

    fun all(): List<String> = buildList {
        addAll(location)
        add(audio)
        add(sms)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
    }

    fun missing(context: Context): List<String> = all().filter { !PermissionHelper.hasPermission(context, it) }

    /** Libellés des fonctions indisponibles faute de permission. */
    fun missingLabels(context: Context): List<String> = buildList {
        if (location.none { PermissionHelper.hasPermission(context, it) }) add("Localisation GPS")
        if (!PermissionHelper.hasPermission(context, audio)) add("Micro (preuve audio)")
        if (!PermissionHelper.hasPermission(context, sms)) add("SMS (alerte des contacts)")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !PermissionHelper.hasPermission(context, Manifest.permission.POST_NOTIFICATIONS)
        ) add("Notifications")
    }

    fun openAppSettings(context: Context) {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

/** Compteur incrémenté à chaque retour au premier plan (pour réévaluer les permissions). */
@Composable
fun rememberResumeTick(): Int {
    val lifecycleOwner = LocalLifecycleOwner.current
    var tick by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) tick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return tick
}

/** Retourne une fonction qui demande toutes les permissions manquantes de SafeTrack. */
@Composable
fun rememberPermissionRequester(onDone: () -> Unit = {}): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { onDone() }
    return {
        val missing = SafeTrackPermissions.missing(context)
        if (missing.isEmpty()) onDone() else launcher.launch(missing.toTypedArray())
    }
}

/** Carte d'avertissement listant les autorisations manquantes, avec bouton pour les accorder. */
@Composable
fun MissingPermissionsCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val tick = rememberResumeTick()
    var refresh by remember { mutableIntStateOf(0) }
    val missing = remember(tick, refresh) { SafeTrackPermissions.missingLabels(context) }
    var asked by remember { mutableStateOf(false) }
    val request = rememberPermissionRequester { refresh++; asked = true }

    if (missing.isEmpty()) return

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Warning, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Autorisations manquantes", fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "Sans elles, l'alerte ne peut pas fonctionner complètement : ${missing.joinToString(", ")}.",
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = request) { Text("Autoriser") }
                if (asked) {
                    OutlinedButton(onClick = { SafeTrackPermissions.openAppSettings(context) }) {
                        Text("Réglages")
                    }
                }
            }
        }
    }
}
