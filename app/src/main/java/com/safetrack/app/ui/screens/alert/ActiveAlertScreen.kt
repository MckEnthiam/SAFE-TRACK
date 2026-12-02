package com.safetrack.app.ui.screens.alert

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.safetrack.app.R
import com.safetrack.app.ui.components.ErrorCard
import com.safetrack.app.ui.components.SafeTrackTopBar
import com.safetrack.app.ui.theme.SafeTrackRed
import com.safetrack.app.util.alertTypeLabel
import com.safetrack.app.util.mapsLink
import com.safetrack.app.util.toDisplayDate
import com.safetrack.app.util.toHHMMSS

@Composable
fun ActiveAlertScreen(
    alertId: String,
    onAlertEnded: () -> Unit,
    viewModel: AlertViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    var showAuthConfirmDialog by remember { mutableStateOf(false) }

    LaunchedEffect(alertId) { viewModel.initAlert(alertId) }

    // Le bouton retour ramène simplement à l'accueil : l'alerte continue en arrière-plan.
    BackHandler { onAlertEnded() }

    val infiniteTransition = rememberInfiniteTransition(label = "pulseMic")
    val micPulse by infiniteTransition.animateFloat(
        initialValue = 0.8f,
        targetValue = 1.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "micScale"
    )

    val detail = state.alertDetail
    val positions = detail?.positions.orEmpty()
    val lastPos = positions.lastOrNull()
    val smsNotifs = detail?.notifications.orEmpty().filter { it.canal == "sms" }

    Scaffold(
        topBar = { SafeTrackTopBar(title = stringResource(R.string.alerte_titre), onBackClick = onAlertEnded) }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = SafeTrackRed, contentColor = Color.White),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Default.Warning, contentDescription = null, tint = Color.White, modifier = Modifier.size(48.dp))
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (state.isEnded) "ALERTE TERMINÉE" else stringResource(R.string.statut_alerte_active),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    detail?.let {
                        Text(alertTypeLabel(it.alert.type), style = MaterialTheme.typography.bodyMedium)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = (state.elapsedSeconds * 1000).toHHMMSS(),
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Black
                    )
                }
            }

            state.errorMessage?.let { ErrorCard(message = it) }

            // Position
            StatusCard(
                icon = Icons.Default.LocationOn,
                title = if (lastPos != null) "Position partagée (${positions.size} points)" else "Recherche de la position GPS…",
                subtitle = lastPos?.let {
                    "Dernière : ${it.timestamp.toDisplayDate()}" + (it.precision?.let { p -> " • ±${p.toInt()} m" } ?: "")
                } ?: "Restez si possible à découvert pour une meilleure précision."
            ) {
                if (lastPos != null) {
                    TextButton(onClick = {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse(mapsLink(lastPos.latitude, lastPos.longitude)))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }) { Text("Voir") }
                }
            }

            // Audio
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(40.dp).clip(CircleShape).background(SafeTrackRed.copy(alpha = 0.2f))
                    ) {
                        Icon(
                            Icons.Default.Mic,
                            contentDescription = null,
                            tint = SafeTrackRed,
                            modifier = Modifier.scale(if (state.isEnded) 1f else micPulse)
                        )
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Column {
                        Text(stringResource(R.string.enregistrement_audio), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            "${detail?.preuves?.size ?: 0} segment(s) de 30 s chiffré(s) AES-256 et horodaté(s)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Contacts prévenus
            Text("Contacts prévenus par SMS", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (smsNotifs.isEmpty()) {
                Text(
                    "Envoi en cours… (le premier SMS part dès que la position est connue, au plus tard après 15 s)",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                smsNotifs.groupBy { it.contactNom }.forEach { (name, list) ->
                    val ok = list.count { it.statut == "envoyee" }
                    val sending = list.count { it.statut == "en_cours" }
                    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp)) {
                        Row(
                            modifier = Modifier.padding(12.dp).fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            AssistChip(
                                onClick = {},
                                label = {
                                    Text(
                                        when {
                                            ok > 0 -> "$ok SMS envoyé(s)"
                                            sending > 0 -> "Envoi en cours…"
                                            else -> "Échec d'envoi"
                                        }
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        when {
                                            ok > 0 -> Icons.Default.CheckCircle
                                            sending > 0 -> Icons.Default.Schedule
                                            else -> Icons.Default.Error
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            )
                        }
                    }
                }
            }

            if (smsNotifs.isNotEmpty() && smsNotifs.none { it.statut != "echouee" }) {
                ErrorCard(message = "Aucun SMS n'a pu partir (réseau, crédit ou carte SIM). Appelez directement les secours ou un proche.")
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (!state.isEnded) {
                // Appel direct des secours : ouvre le composeur avec le numéro, l'alerte continue
                Button(
                    onClick = {
                        try {
                            context.startActivity(
                                Intent(Intent.ACTION_DIAL, Uri.parse("tel:${viewModel.emergencyNumber}"))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        } catch (_: Exception) {}
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SafeTrackRed, contentColor = Color.White),
                    modifier = Modifier.fillMaxWidth().height(52.dp)
                ) {
                    Icon(Icons.Default.Call, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Appeler les secours (${viewModel.emergencyNumber})", fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = { showAuthConfirmDialog = true },
                    enabled = !state.isEnding,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    modifier = Modifier.fillMaxWidth().height(52.dp)
                ) {
                    if (state.isEnding) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    } else {
                        Text(stringResource(R.string.terminer_alerte), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                Button(onClick = onAlertEnded, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Retour à l'accueil") }
            }
        }
    }

    if (showAuthConfirmDialog) {
        var passwordInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAuthConfirmDialog = false },
            title = { Text(stringResource(R.string.confirmer_fin_alerte)) },
            text = {
                Column {
                    Text(stringResource(R.string.confirmer_fin_description))
                    Spacer(modifier = Modifier.height(16.dp))
                    OutlinedTextField(
                        value = passwordInput,
                        onValueChange = { passwordInput = it },
                        label = { Text(stringResource(R.string.mot_de_passe_label)) },
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    showAuthConfirmDialog = false
                    viewModel.endAlert(alertId, passwordInput, onAlertEnded)
                }) { Text(stringResource(R.string.confirmer)) }
            },
            dismissButton = {
                TextButton(onClick = { showAuthConfirmDialog = false }) { Text(stringResource(R.string.annuler)) }
            }
        )
    }
}

@Composable
private fun StatusCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    action: @Composable () -> Unit = {}
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = SafeTrackRed, modifier = Modifier.size(32.dp))
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            action()
        }
    }
}
