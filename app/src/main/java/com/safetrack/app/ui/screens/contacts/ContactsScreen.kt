package com.safetrack.app.ui.screens.contacts

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.safetrack.app.R
import com.safetrack.app.domain.model.Contact
import com.safetrack.app.domain.repository.ContactDroits
import com.safetrack.app.ui.components.EmptyState
import com.safetrack.app.ui.components.LoadingState
import com.safetrack.app.ui.components.SafeTrackTopBar

@Composable
fun ContactsScreen(
    viewModel: ContactsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    var showAddDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            SafeTrackTopBar(title = stringResource(R.string.contacts_titre))
        },
        floatingActionButton = {
            if (state.selectedTab == 0) {
                FloatingActionButton(
                    onClick = { showAddDialog = true },
                    modifier = Modifier.size(56.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = stringResource(R.string.ajouter_contact)
                    )
                }
            }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            TabRow(selectedTabIndex = state.selectedTab) {
                Tab(
                    selected = state.selectedTab == 0,
                    onClick = { viewModel.selectTab(0) },
                    text = { Text(stringResource(R.string.mes_contacts)) },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                )
                Tab(
                    selected = state.selectedTab == 1,
                    onClick = { viewModel.selectTab(1) },
                    text = { Text(stringResource(R.string.je_protege)) },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                )
            }

            if (state.isLoading) {
                LoadingState()
            } else if (state.selectedTab == 0) {
                if (state.contacts.isEmpty()) {
                    EmptyState(
                        title = stringResource(R.string.aucun_contact),
                        description = stringResource(R.string.aucun_contact_description)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(state.contacts) { contact ->
                            ContactCard(
                                contact = contact,
                                onRevoke = { viewModel.revokeContact(contact.id) }
                            )
                        }
                    }
                }
            } else {
                if (state.protectedUsers.isEmpty()) {
                    EmptyState(
                        title = "Aucune personne",
                        description = "Personne ne vous a encore ajouté comme contact de confiance."
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(state.protectedUsers) { user ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Text(
                                        text = user.nom,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    user.telephone?.let {
                                        Text(
                                            text = it,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddContactDialog(
            onDismiss = { showAddDialog = false },
            onConfirm = { nom, tel, droits ->
                viewModel.addContact(nom, tel, droits) {
                    showAddDialog = false
                }
            }
        )
    }
}

@Composable
fun ContactCard(
    contact: Contact,
    onRevoke: () -> Unit
) {
    val context = LocalContext.current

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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = contact.nom,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = contact.telephone,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Status chip
                val statusText = when (contact.statut) {
                    "actif" -> stringResource(R.string.statut_actif)
                    "revoque" -> stringResource(R.string.statut_revoque)
                    else -> stringResource(R.string.statut_en_attente)
                }
                SuggestionChip(
                    onClick = {},
                    label = { Text(statusText) }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Rights summary
            val rights = mutableListOf<String>()
            if (contact.droitAlertes) rights.add("Alertes")
            if (contact.droitPosition) rights.add("Position")
            if (contact.droitPreuves) rights.add("Preuves")

            Text(
                text = "Droits : ${rights.joinToString(", ")}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                // SMS invite button
                IconButton(
                    onClick = {
                        val smsIntent = Intent(Intent.ACTION_VIEW).apply {
                            data = Uri.parse("sms:${contact.telephone}")
                            putExtra("sms_body", "Bonjour, je t'ai ajouté comme contact de confiance sur SafeTrack pour ma sécurité.")
                        }
                        context.startActivity(smsIntent)
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = stringResource(R.string.inviter_sms)
                    )
                }

                // Revoke button
                IconButton(
                    onClick = onRevoke,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = stringResource(R.string.revoquer_acces),
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
fun AddContactDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, String, ContactDroits) -> Unit
) {
    var nom by remember { mutableStateOf("") }
    var telephone by remember { mutableStateOf("") }
    var alertes by remember { mutableStateOf(true) }
    var position by remember { mutableStateOf(true) }
    var preuves by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.ajouter_contact)) },
        text = {
            Column {
                OutlinedTextField(
                    value = nom,
                    onValueChange = { nom = it },
                    label = { Text(stringResource(R.string.nom_contact_label)) },
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
                    singleLine = true
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = telephone,
                    onValueChange = { telephone = it },
                    label = { Text(stringResource(R.string.telephone_label)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
                    singleLine = true
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.droits_label),
                    style = MaterialTheme.typography.titleSmall
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.droit_alertes))
                    Switch(checked = alertes, onCheckedChange = { alertes = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.droit_position))
                    Switch(checked = position, onCheckedChange = { position = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.droit_preuves))
                    Switch(checked = preuves, onCheckedChange = { preuves = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (nom.isNotBlank() && telephone.isNotBlank()) {
                        onConfirm(nom, telephone, ContactDroits(alertes, position, preuves))
                    }
                },
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                Text(stringResource(R.string.enregistrer))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) {
                Text(stringResource(R.string.annuler))
            }
        }
    )
}
