package com.safetrack.app.ui.screens.home

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.safetrack.app.R
import com.safetrack.app.ui.components.ErrorCard
import com.safetrack.app.ui.components.MissingPermissionsCard
import com.safetrack.app.ui.components.SafeTrackTopBar
import com.safetrack.app.ui.components.SosButton
import com.safetrack.app.ui.components.rememberResumeTick
import com.safetrack.app.ui.theme.SafeTrackRed
import com.safetrack.app.util.alertTypeLabel

@Composable
fun HomeScreen(
    onNavigateToActiveAlert: (String) -> Unit,
    onNavigateToContacts: () -> Unit = {},
    viewModel: HomeViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current

    // Réévalue GPS / SIM / protection à chaque retour sur l'écran
    val resumeTick = rememberResumeTick()
    LaunchedEffect(resumeTick) { viewModel.refreshSystemStatus() }

    Scaffold(
        topBar = { SafeTrackTopBar(title = stringResource(R.string.accueil_titre)) }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Bandeau d'état
            val active = state.activeAlert
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (active != null) SafeTrackRed else MaterialTheme.colorScheme.primaryContainer,
                    contentColor = if (active != null) Color.White else MaterialTheme.colorScheme.onPrimaryContainer
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (active != null) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = Color.White, modifier = Modifier.size(32.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (active != null) stringResource(R.string.statut_alerte_active) else stringResource(R.string.statut_securise),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (active != null) {
                            Text(alertTypeLabel(active.type), style = MaterialTheme.typography.bodySmall)
                        } else if (state.isGuardEnabled) {
                            Text("Protection en arrière-plan active", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (active != null) {
                        Button(
                            onClick = { onNavigateToActiveAlert(active.id) },
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = SafeTrackRed)
                        ) { Text("Voir", fontWeight = FontWeight.Bold) }
                    }
                }
            }

            state.errorMessage?.let { ErrorCard(message = it) }

            MissingPermissionsCard()

            state.systemWarnings.forEach { warning ->
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(warning, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        if (warning.contains("localisation", ignoreCase = true)) {
                            TextButton(onClick = {
                                try {
                                    context.startActivity(
                                        Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                } catch (_: Exception) {}
                            }) { Text("Activer") }
                        }
                    }
                }
            }

            if (state.contacts.isEmpty()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Aucun contact de confiance", fontWeight = FontWeight.Bold)
                        Text(
                            "Ajoutez au moins un proche : c'est lui qui recevra votre alerte et votre position par SMS.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        TextButton(onClick = onNavigateToContacts) { Text("Ajouter un contact") }
                    }
                }
            } else if (active == null) {
                Text(
                    text = "${state.contacts.size} contact(s) de confiance seront prévenus par SMS",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Bouton SOS
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)
            ) {
                SosButton(
                    onSosTriggered = {
                        if (active != null) onNavigateToActiveAlert(active.id) else viewModel.onSosPressed()
                    },
                    enabled = !state.isLoading && state.pending == null
                )
            }

            // Détections automatiques
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    ToggleRow(
                        title = stringResource(R.string.detection_secousse),
                        subtitle = "Secouez fortement le téléphone 3 fois",
                        checked = state.isShakeEnabled,
                        onChange = { viewModel.toggleShake(it) }
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    ToggleRow(
                        title = "Détection de chute",
                        subtitle = "Chute suivie d'une immobilité",
                        checked = state.isFallDetectionEnabled,
                        onChange = { viewModel.toggleFallDetection(it) }
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    ToggleRow(
                        title = "Protection en arrière-plan",
                        subtitle = "Détection active même écran éteint ou application fermée, et suivi des objets Bluetooth. Consomme un peu plus de batterie.",
                        checked = state.isGuardEnabled,
                        onChange = { viewModel.toggleGuard(it) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
