package com.safetrack.app.ui.screens.contacts

import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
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
import com.safetrack.app.ui.components.ErrorCard
import com.safetrack.app.ui.components.LoadingState
import com.safetrack.app.ui.components.SafeTrackTopBar

@Composable
fun ContactsScreen(
    viewModel: ContactsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    var showAddDialog by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Contact?>(null) }
    var deleting by remember { mutableStateOf<Contact?>(null) }

    Scaffold(
        topBar = { SafeTrackTopBar(title = stringResource(R.string.contacts_titre)) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { viewModel.clearError(); showAddDialog = true },
                icon = { Icon(Icons.Default.PersonAdd, contentDescription = null) },
                text = { Text(stringResource(R.string.ajouter_contact)) }
            )
        }
    ) { paddingValues ->
        Column(modifier = Modifier.fillMaxSize().padding(paddingValues)) {
            if (state.isLoading) {
                LoadingState()
            } else if (state.contacts.isEmpty()) {
                EmptyState(
                    title = stringResource(R.string.aucun_contact),
                    description = stringResource(R.string.aucun_contact_description)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        Text(
                            "Choisissez pour chaque contact ce qu'il reçoit : alertes, position, preuves.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    items(state.contacts, key = { it.id }) { contact ->
                        ContactCard(
                            contact = contact,
                            onEdit = { viewModel.clearError(); editing = contact },
                            onDelete = { deleting = contact },
                            onToggleSuspended = { viewModel.toggleSuspended(contact) }
                        )
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        ContactDialog(
            title = stringResource(R.string.ajouter_contact),
            error = state.errorMessage,
            onDismiss = { showAddDialog = false },
            onConfirm = { nom, tel, droits ->
                viewModel.addContact(nom, tel, droits) { showAddDialog = false }
            }
        )
    }

    editing?.let { c ->
        ContactDialog(
            title = stringResource(R.string.modifier_contact),
            initial = c,
            error = state.errorMessage,
            onDismiss = { editing = null },
            onConfirm = { nom, tel, droits ->
                viewModel.updateContact(c.id, nom, tel, droits) { editing = null }
            }
        )
    }

    deleting?.let { c ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Supprimer ${c.nom} ?") },
            text = { Text("Ce contact ne recevra plus vos alertes ni votre position.") },
            confirmButton = {
                Button(
                    onClick = { viewModel.deleteContact(c.id); deleting = null },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text(stringResource(R.string.supprimer)) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.annuler)) } }
        )
    }
}

@Composable
fun ContactCard(
    contact: Contact,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onToggleSuspended: () -> Unit
) {
    val context = LocalContext.current
    val suspended = contact.statut == "revoque"

    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(contact.nom, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(contact.telephone, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                FilterChip(
                    selected = !suspended,
                    onClick = onToggleSuspended,
                    label = { Text(if (suspended) "Suspendu" else stringResource(R.string.statut_actif)) }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            val rights = buildList {
                if (contact.droitAlertes) add("Alertes")
                if (contact.droitPosition) add("Position")
                if (contact.droitPreuves) add("Preuves")
            }
            Text(
                text = "Reçoit : ${rights.ifEmpty { listOf("rien") }.joinToString(", ")}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                IconButton(onClick = {
                    val smsIntent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${contact.telephone}")).apply {
                        putExtra(
                            "sms_body",
                            "Bonjour, je t'ai ajouté(e) comme contact de confiance sur SafeTrack. En cas de danger, tu recevras un SMS avec ma position. Merci de garder ton téléphone joignable."
                        )
                    }
                    try { context.startActivity(smsIntent) } catch (_: Exception) {}
                }) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = stringResource(R.string.inviter_sms))
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.modifier))
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.supprimer), tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
fun ContactDialog(
    title: String,
    initial: Contact? = null,
    error: String?,
    onDismiss: () -> Unit,
    onConfirm: (String, String, ContactDroits) -> Unit
) {
    val context = LocalContext.current
    var nom by remember { mutableStateOf(initial?.nom ?: "") }
    var telephone by remember { mutableStateOf(initial?.telephone ?: "") }
    var alertes by remember { mutableStateOf(initial?.droitAlertes ?: true) }
    var position by remember { mutableStateOf(initial?.droitPosition ?: true) }
    var preuves by remember { mutableStateOf(initial?.droitPreuves ?: false) }

    // Sélection dans le répertoire du téléphone (aucune permission de lecture des contacts requise)
    val pickContact = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data ?: return@rememberLauncherForActivityResult
        try {
            context.contentResolver.query(
                uri,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                ),
                null, null, null
            )?.use { c ->
                if (c.moveToFirst()) {
                    nom = c.getString(0) ?: nom
                    telephone = c.getString(1) ?: telephone
                }
            }
        } catch (_: Exception) {}
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                error?.let { ErrorCard(message = it); Spacer(Modifier.height(4.dp)) }
                if (initial == null) {
                    OutlinedButton(
                        onClick = {
                            pickContact.launch(
                                Intent(Intent.ACTION_PICK).setType(ContactsContract.CommonDataKinds.Phone.CONTENT_TYPE)
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Contacts, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Choisir dans le répertoire")
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }
                OutlinedTextField(
                    value = nom,
                    onValueChange = { nom = it },
                    label = { Text(stringResource(R.string.nom_contact_label)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = telephone,
                    onValueChange = { telephone = it },
                    label = { Text(stringResource(R.string.telephone_label)) },
                    placeholder = { Text("+228 90 00 00 00") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(stringResource(R.string.droits_label), style = MaterialTheme.typography.titleSmall)
                RightRow(stringResource(R.string.droit_alertes), alertes) { alertes = it }
                RightRow(stringResource(R.string.droit_position), position) { position = it }
                RightRow(stringResource(R.string.droit_preuves), preuves) { preuves = it }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(nom, telephone, ContactDroits(alertes, position, preuves)) },
                enabled = nom.isNotBlank() && telephone.isNotBlank()
            ) { Text(stringResource(R.string.enregistrer)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.annuler)) } }
    )
}

@Composable
private fun RightRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
