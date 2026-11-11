package com.safetrack.app.ui.screens.tracker

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.safetrack.app.BuildConfig
import com.safetrack.app.R
import com.safetrack.app.domain.model.Tracker
import com.safetrack.app.ui.components.EmptyState
import com.safetrack.app.ui.components.LoadingState
import com.safetrack.app.ui.components.SafeTrackTopBar
import com.safetrack.app.ui.theme.SafeTrackRed

@Composable
fun TrackerScreen(
    onBack: () -> Unit,
    viewModel: TrackerViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    var showAddDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            SafeTrackTopBar(
                title = stringResource(R.string.trackers_titre),
                onBackClick = onBack
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                modifier = Modifier.size(56.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = stringResource(R.string.ajouter_tracker)
                )
            }
        }
    ) { paddingValues ->
        if (state.isLoading) {
            LoadingState()
        } else if (state.trackers.isEmpty()) {
            EmptyState(
                title = stringResource(R.string.aucun_tracker),
                description = "Ajoutez un tracker physique ou virtuel pour suivre vos biens ou véhicules."
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(state.trackers) { tracker ->
                    TrackerItemCard(
                        tracker = tracker,
                        onArm = { lat, lon, radius -> viewModel.armTracker(tracker.id, lat, lon, radius) },
                        onDisarm = { viewModel.disarmTracker(tracker.id) },
                        onSimulate = { lat, lon -> viewModel.simulatePosition(tracker.id, lat, lon) }
                    )
                }
            }
        }
    }

    if (showAddDialog) {
        var nom by remember { mutableStateOf("") }
        var type by remember { mutableStateOf("gps") }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text(stringResource(R.string.ajouter_tracker)) },
            text = {
                Column {
                    OutlinedTextField(
                        value = nom,
                        onValueChange = { nom = it },
                        label = { Text(stringResource(R.string.nom_tracker_label)) },
                        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
                        singleLine = true
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = type,
                        onValueChange = { type = it },
                        label = { Text(stringResource(R.string.type_tracker_label)) },
                        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (nom.isNotBlank()) {
                            viewModel.addTracker(nom, type) {
                                showAddDialog = false
                            }
                        }
                    },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(stringResource(R.string.enregistrer))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showAddDialog = false },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(stringResource(R.string.annuler))
                }
            }
        )
    }
}

@Composable
fun TrackerItemCard(
    tracker: Tracker,
    onArm: (Double, Double, Double) -> Unit,
    onDisarm: () -> Unit,
    onSimulate: (Double, Double) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = tracker.nom,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Type : ${tracker.type}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                SuggestionChip(
                    onClick = {},
                    label = { Text(if (tracker.arme) "Armé" else "Désarmé") }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (tracker.arme) {
                    Button(
                        onClick = onDisarm,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.disarm_tracker),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    Button(
                        onClick = { onArm(48.8566, 2.3522, 100.0) },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text(stringResource(R.string.arm_tracker))
                    }
                }

                // Simulator button in debug mode
                if (BuildConfig.DEBUG) {
                    OutlinedButton(
                        onClick = { onSimulate(48.8600, 2.3600) },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = stringResource(R.string.simuler_position),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Simuler")
                    }
                }
            }
        }
    }
}
