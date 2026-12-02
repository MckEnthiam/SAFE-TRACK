package com.safetrack.app.ui.screens.profile

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.safetrack.app.R
import com.safetrack.app.ui.components.ErrorCard
import com.safetrack.app.ui.components.LoadingState
import com.safetrack.app.ui.components.SafeTrackTopBar
import com.safetrack.app.util.ShareUtil

@Composable
fun ProfileScreen(
    onNavigateToTrackers: () -> Unit,
    onNavigateToConsent: () -> Unit,
    onNavigateToLegal: (String) -> Unit,
    onNavigateToAbout: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToAuthority: () -> Unit,
    onLogout: () -> Unit,
    viewModel: ProfileViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var showEditDialog by remember { mutableStateOf(false) }
    var showDisable2FA by remember { mutableStateOf(false) }

    LaunchedEffect(state.exportedFile) {
        state.exportedFile?.let {
            ShareUtil.shareFile(context, it, "application/json", "Mes données SafeTrack")
            viewModel.consumeExport()
        }
    }

    Scaffold(
        topBar = { SafeTrackTopBar(title = stringResource(R.string.profil_titre)) }
    ) { paddingValues ->
        if (state.isLoading) {
            LoadingState()
            return@Scaffold
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (state.twoFactorSetup == null) {
                state.errorMessage?.let { ErrorCard(message = it) }
            }
            state.successMessage?.let {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                    Text(it, modifier = Modifier.padding(16.dp).fillMaxWidth())
                }
            }

            val user = state.user
            Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(user?.nom ?: "Utilisateur", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(user?.email ?: "", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    user?.telephone?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = { viewModel.clearMessages(); showEditDialog = true }) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.modifier_profil))
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    ProfileNavRow(Icons.Default.GpsFixed, stringResource(R.string.trackers_titre), onNavigateToTrackers)
                    HorizontalDivider()
                    ProfileNavRow(Icons.Default.Security, "Preuves & autorités", onNavigateToAuthority)
                }
            }

            Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "Sécurité & Confidentialité",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.deux_facteurs_titre))
                            Text(
                                "Code d'une application d'authentification demandé à la connexion",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = user?.deuxFacteursActif == true,
                            onCheckedChange = { enable ->
                                viewModel.clearMessages()
                                if (enable) viewModel.start2FA() else showDisable2FA = true
                            }
                        )
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    ProfileNavRow(Icons.Default.Lock, stringResource(R.string.gestion_consentements), onNavigateToConsent)
                    ProfileNavRow(Icons.Default.Download, stringResource(R.string.exporter_donnees)) { viewModel.exportData() }
                }
            }

            Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    ProfileNavRow(Icons.Default.Settings, stringResource(R.string.parametres_titre), onNavigateToSettings)
                    HorizontalDivider()
                    ProfileNavRow(Icons.Default.Description, stringResource(R.string.cgu)) { onNavigateToLegal("cgu") }
                    HorizontalDivider()
                    ProfileNavRow(Icons.Default.PrivacyTip, stringResource(R.string.confidentialite)) { onNavigateToLegal("confidentialite") }
                    HorizontalDivider()
                    ProfileNavRow(Icons.Default.Info, stringResource(R.string.a_propos), onNavigateToAbout)
                }
            }

            Button(
                onClick = { viewModel.logout(onLogout) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) { Text(stringResource(R.string.deconnexion)) }

            TextButton(
                onClick = { showDeleteConfirmDialog = true },
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.supprimer_compte)) }
        }
    }

    if (showEditDialog) {
        var nom by remember { mutableStateOf(state.user?.nom ?: "") }
        var tel by remember { mutableStateOf(state.user?.telephone ?: "") }
        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            title = { Text(stringResource(R.string.modifier_profil)) },
            text = {
                Column {
                    OutlinedTextField(
                        value = nom, onValueChange = { nom = it },
                        label = { Text(stringResource(R.string.nom_label)) },
                        singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = tel, onValueChange = { tel = it },
                        label = { Text(stringResource(R.string.telephone_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = { viewModel.updateProfile(nom, tel); showEditDialog = false }, enabled = nom.isNotBlank()) {
                    Text(stringResource(R.string.enregistrer))
                }
            },
            dismissButton = { TextButton(onClick = { showEditDialog = false }) { Text(stringResource(R.string.annuler)) } }
        )
    }

    state.twoFactorSetup?.let { setup ->
        var code by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { viewModel.cancel2FA() },
            title = { Text("Activer la 2FA") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        "1. Installez une application d'authentification (Google Authenticator, Microsoft Authenticator, Aegis…).\n" +
                            "2. Ajoutez un compte avec cette clé (ou le bouton ci-dessous) :",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(8.dp))
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Text(
                            setup.secret.chunked(4).joinToString(" "),
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                    TextButton(onClick = {
                        try {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(setup.otpAuthUri)))
                        } catch (_: Exception) {}
                    }) { Text("Ouvrir dans l'application d'authentification") }
                    Text("3. Saisissez le code à 6 chiffres affiché :", style = MaterialTheme.typography.bodyMedium)
                    state.errorMessage?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    OutlinedTextField(
                        value = code,
                        onValueChange = { v -> code = v.filter { it.isDigit() }.take(6) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = { Button(onClick = { viewModel.confirm2FA(code) }, enabled = code.length == 6) { Text("Activer") } },
            dismissButton = { TextButton(onClick = { viewModel.cancel2FA() }) { Text(stringResource(R.string.annuler)) } }
        )
    }

    if (showDisable2FA) {
        var code by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showDisable2FA = false },
            title = { Text("Désactiver la 2FA") },
            text = {
                Column {
                    Text("Saisissez le code actuel de votre application d'authentification.")
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = code,
                        onValueChange = { v -> code = v.filter { it.isDigit() }.take(6) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = { viewModel.disable2FA(code); showDisable2FA = false }, enabled = code.length == 6) { Text("Désactiver") }
            },
            dismissButton = { TextButton(onClick = { showDisable2FA = false }) { Text(stringResource(R.string.annuler)) } }
        )
    }

    if (showDeleteConfirmDialog) {
        var password by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showDeleteConfirmDialog = false },
            title = { Text(stringResource(R.string.supprimer_compte)) },
            text = {
                Column {
                    Text("Cette action est irréversible. Contacts, trackers, historique et preuves seront définitivement effacés de ce téléphone.")
                    Spacer(modifier = Modifier.height(16.dp))
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(stringResource(R.string.mot_de_passe_label)) },
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirmDialog = false
                        viewModel.deleteAccount(password, onLogout)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text(stringResource(R.string.confirmer)) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirmDialog = false }) { Text(stringResource(R.string.annuler)) }
            }
        )
    }
}

@Composable
fun ProfileNavRow(
    icon: ImageVector,
    title: String,
    onClick: () -> Unit
) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(24.dp))
            Spacer(modifier = Modifier.width(16.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
                color = MaterialTheme.colorScheme.onSurface
            )
            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
