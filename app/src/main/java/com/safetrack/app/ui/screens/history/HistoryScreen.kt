package com.safetrack.app.ui.screens.history

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.safetrack.app.R
import com.safetrack.app.domain.model.Alert
import com.safetrack.app.ui.components.EmptyState
import com.safetrack.app.ui.components.LoadingState
import com.safetrack.app.ui.components.SafeTrackTopBar
import com.safetrack.app.ui.theme.SafeTrackRed
import com.safetrack.app.util.alertStatusLabel
import com.safetrack.app.util.alertTypeLabel
import com.safetrack.app.util.toDisplayDate

@Composable
fun HistoryScreen(
    onNavigateToDetail: (String) -> Unit,
    viewModel: HistoryViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()

    Scaffold(
        topBar = {
            SafeTrackTopBar(title = stringResource(R.string.historique_titre))
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            // Filter row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = state.selectedTypeFilter == "tous",
                    onClick = { viewModel.filterByType("tous") },
                    label = { Text("Tous") }
                )
                FilterChip(
                    selected = state.selectedTypeFilter == "manuel",
                    onClick = { viewModel.filterByType("manuel") },
                    label = { Text("Manuel") }
                )
                FilterChip(
                    selected = state.selectedTypeFilter == "chute",
                    onClick = { viewModel.filterByType("chute") },
                    label = { Text("Chute") }
                )
                FilterChip(
                    selected = state.selectedTypeFilter == "secousse",
                    onClick = { viewModel.filterByType("secousse") },
                    label = { Text("Secousse") }
                )
                FilterChip(
                    selected = state.selectedTypeFilter == "deplacement_suspect",
                    onClick = { viewModel.filterByType("deplacement_suspect") },
                    label = { Text("Objets") }
                )
            }

            if (state.isLoading) {
                LoadingState()
            } else if (state.filteredAlerts.isEmpty()) {
                EmptyState(
                    title = stringResource(R.string.aucun_historique),
                    description = "Aucune alerte enregistrée dans cette catégorie."
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(state.filteredAlerts) { alert ->
                        AlertHistoryCard(
                            alert = alert,
                            onClick = { onNavigateToDetail(alert.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AlertHistoryCard(
    alert: Alert,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = alertTypeLabel(alert.type),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = SafeTrackRed
                )
                SuggestionChip(
                    onClick = {},
                    label = { Text(alertStatusLabel(alert.statut)) }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Début : ${alert.debuteLe.toDisplayDate()}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            alert.termineeLe?.let {
                Text(
                    text = "Fin : ${it.toDisplayDate()}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
