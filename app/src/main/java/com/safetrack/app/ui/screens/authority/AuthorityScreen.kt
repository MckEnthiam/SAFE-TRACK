package com.safetrack.app.ui.screens.authority

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.safetrack.app.data.datastore.SessionManager
import com.safetrack.app.data.local.dao.AuditDao
import com.safetrack.app.data.local.toDomain
import com.safetrack.app.domain.model.Alert
import com.safetrack.app.domain.model.AuditEntry
import com.safetrack.app.domain.repository.AlertRepository
import com.safetrack.app.ui.components.SafeTrackTopBar
import com.safetrack.app.util.alertTypeLabel
import com.safetrack.app.util.toDisplayDate
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AuthorityViewModel @Inject constructor(
    alertRepository: AlertRepository,
    auditDao: AuditDao,
    sessionManager: SessionManager
) : ViewModel() {
    val alerts: StateFlow<List<Alert>> = alertRepository.observeAlerts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val journal: StateFlow<List<AuditEntry>> = sessionManager.userIdFlow
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else auditDao.observeForUser(id).map { l -> l.map { it.toDomain() } } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
}

/**
 * Mise à disposition des preuves aux autorités, dans un cadre contrôlé :
 * l'utilisateur choisit l'alerte, se ré-authentifie, indique le motif ; le dossier
 * (rapport + trajet + audios + empreintes SHA-256) est généré et chaque export est journalisé.
 */
@Composable
fun AuthorityScreen(
    onBack: () -> Unit,
    onOpenAlert: (String) -> Unit,
    viewModel: AuthorityViewModel = hiltViewModel()
) {
    val alerts by viewModel.alerts.collectAsState()
    val journal by viewModel.journal.collectAsState()

    Scaffold(
        topBar = { SafeTrackTopBar(title = "Preuves & autorités", onBackClick = onBack) }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(paddingValues),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
                        Icon(Icons.Default.Gavel, contentDescription = null)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            "En cas d'enquête, ouvrez l'alerte concernée puis « Exporter le dossier de preuves ». " +
                                "Le dossier contient un rapport, le trajet GPS horodaté, les enregistrements audio et leurs empreintes SHA-256 " +
                                "permettant de prouver qu'ils n'ont pas été modifiés. Vous seul décidez à qui le transmettre ; chaque export est consigné ci-dessous.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
            item {
                Text("Alertes enregistrées", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
            }
            if (alerts.isEmpty()) {
                item { Text("Aucune alerte pour le moment.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            items(alerts, key = { it.id }) { alert ->
                Card(
                    modifier = Modifier.fillMaxWidth().clickable { onOpenAlert(alert.id) },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(alertTypeLabel(alert.type), fontWeight = FontWeight.Bold)
                            Text(alert.debuteLe.toDisplayDate(), style = MaterialTheme.typography.bodySmall)
                        }
                        Icon(Icons.Default.ChevronRight, contentDescription = "Ouvrir")
                    }
                }
            }
            item {
                Text("Journal d'audit", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp))
            }
            if (journal.isEmpty()) {
                item { Text("Aucune action enregistrée.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            items(journal, key = { it.id }) { entry ->
                Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Text("${entry.date.toDisplayDate()} • ${entry.action.replace('_', ' ')}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Text(entry.details, style = MaterialTheme.typography.bodySmall)
                }
                HorizontalDivider()
            }
        }
    }
}
