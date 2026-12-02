package com.safetrack.app.ui.screens.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.safetrack.app.R
import com.safetrack.app.data.datastore.SessionManager
import com.safetrack.app.data.sms.AlertNotifier
import com.safetrack.app.data.sms.SmsSender
import com.safetrack.app.ui.components.MissingPermissionsCard
import com.safetrack.app.ui.components.SafeTrackTopBar
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val sessionManager: SessionManager,
    private val notifier: AlertNotifier,
    private val smsSender: SmsSender,
    private val sounds: com.safetrack.app.util.SoundEffects
) : ViewModel() {
    private val _soundEffects = MutableStateFlow(sessionManager.soundEffectsEnabled)
    val soundEffects = _soundEffects.asStateFlow()

    fun setSoundEffects(enabled: Boolean) {
        sessionManager.soundEffectsEnabled = enabled
        _soundEffects.value = enabled
        if (enabled) sounds.confirmed()
    }

    private val _interval = MutableStateFlow(sessionManager.smsUpdateIntervalMinutes)
    val interval = _interval.asStateFlow()
    private val _testResult = MutableStateFlow<String?>(null)
    val testResult = _testResult.asStateFlow()
    private val _emergencyNumber = MutableStateFlow(sessionManager.emergencyNumber)
    val emergencyNumber = _emergencyNumber.asStateFlow()

    fun setEmergencyNumber(value: String) {
        _emergencyNumber.value = value.filter { it.isDigit() || it == '+' }.take(16)
        if (_emergencyNumber.value.isNotBlank()) sessionManager.emergencyNumber = _emergencyNumber.value
    }

    fun setInterval(minutes: Int) {
        sessionManager.smsUpdateIntervalMinutes = minutes
        _interval.value = sessionManager.smsUpdateIntervalMinutes
    }

    fun sendTestSms() {
        val userId = sessionManager.getUserId() ?: return
        viewModelScope.launch {
            smsSender.unavailableReason()?.let { reason ->
                _testResult.value = "Envoi impossible. $reason"
                return@launch
            }
            val (ok, total) = notifier.sendTest(userId)
            _testResult.value = when {
                total == 0 -> "Aucun contact ne reçoit les alertes. Ajoutez-en dans l'onglet Contacts."
                ok == total -> "SMS de test remis au réseau pour $ok contact(s). Vérifiez qu'ils l'ont bien reçu."
                else -> "$ok SMS envoyé(s) sur $total. Vérifiez les numéros et votre crédit."
            }
        }
    }
}

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val interval by viewModel.interval.collectAsState()
    val testResult by viewModel.testResult.collectAsState()
    val emergencyNumber by viewModel.emergencyNumber.collectAsState()
    val soundEffects by viewModel.soundEffects.collectAsState()
    val context = LocalContext.current

    Scaffold(
        topBar = { SafeTrackTopBar(title = stringResource(R.string.parametres_titre), onBackClick = onBack) }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Column(Modifier.padding(16.dp)) {
                    Text("Mode autonome", fontWeight = FontWeight.Bold)
                    Text(
                        "SafeTrack fonctionne entièrement sur ce téléphone : aucun serveur ni ordinateur n'est nécessaire. " +
                            "Les alertes partent par SMS (réseau GSM, sans Internet). Vos données sont stockées chiffrées sur l'appareil.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            MissingPermissionsCard()

            Text("Mises à jour de position pendant une alerte", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                "Un SMS avec votre nouvelle position est envoyé au plus toutes les $interval minute(s) si vous vous déplacez " +
                    "(et au moins toutes les 10 minutes sinon).",
                style = MaterialTheme.typography.bodyMedium
            )
            Slider(
                value = interval.toFloat(),
                onValueChange = { viewModel.setInterval(it.toInt()) },
                valueRange = 1f..15f,
                steps = 13
            )

            HorizontalDivider()

            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Effets sonores", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Bips du décompte, son de déclenchement et de fin d'alerte. Ils se taisent aussi quand le téléphone est en mode silencieux.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                Spacer(Modifier.width(12.dp))
                Switch(checked = soundEffects, onCheckedChange = { viewModel.setSoundEffects(it) })
            }

            HorizontalDivider()

            Text("Numéro des secours", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                "Proposé en un geste sur l'écran d'alerte (117 : police au Togo, 118 : pompiers, 112 : urgence internationale).",
                style = MaterialTheme.typography.bodyMedium
            )
            OutlinedTextField(
                value = emergencyNumber,
                onValueChange = { viewModel.setEmergencyNumber(it) },
                label = { Text("Numéro d'urgence") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            HorizontalDivider()

            Text("Fiabilité en arrière-plan", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                "Certains téléphones (Tecno, Infinix, Xiaomi, Samsung…) arrêtent les applications pour économiser la batterie. " +
                    "Pour que l'alerte et la protection ne soient jamais interrompues, réglez SafeTrack sur « Non restreinte » / « Ne pas optimiser ».",
                style = MaterialTheme.typography.bodyMedium
            )
            OutlinedButton(
                onClick = {
                    try {
                        context.startActivity(
                            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    } catch (_: Exception) {
                        try {
                            context.startActivity(
                                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        } catch (_: Exception) {}
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Ouvrir les réglages de batterie") }

            HorizontalDivider()

            Text("Tester l'envoi", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                "Envoie un SMS de test (sans déclencher d'alerte) aux contacts qui reçoivent les alertes.",
                style = MaterialTheme.typography.bodyMedium
            )
            Button(onClick = { viewModel.sendTestSms() }, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                Text("Envoyer un SMS de test")
            }
            testResult?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        }
    }
}
