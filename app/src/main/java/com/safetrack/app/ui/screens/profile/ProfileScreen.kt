package com.safetrack.app.ui.screens.profile

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.safetrack.app.BuildConfig
import com.safetrack.app.R
import com.safetrack.app.ui.components.ErrorCard
import com.safetrack.app.ui.components.LoadingState
import com.safetrack.app.ui.components.SafeTrackTopBar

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
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            SafeTrackTopBar(title = stringResource(R.string.profil_titre))
        }
    ) { paddingValues ->
        if (state.isLoading) {
            LoadingState()
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                state.errorMessage?.let {
                    ErrorCard(message = it)
                }

                // User Info Header Card
                val user = state.user
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = user?.nom ?: "Utilisateur",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = user?.email ?: "",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        user?.telephone?.let {
                            Text(
                                text = it,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Trackers & Authority Links
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                        ProfileNavRow(
                            icon = Icons.Default.GpsFixed,
                            title = stringResource(R.string.trackers_titre),
                            onClick = onNavigateToTrackers
                        )
                        HorizontalDivider()
                        ProfileNavRow(
                            icon = Icons.Default.Security,
                            title = "Demandes autorités",
                            onClick = onNavigateToAuthority
                        )
                    }
                }

                // Security & Privacy Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Sécurité & Confidentialité",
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
                            Text(stringResource(R.string.deux_facteurs_activer))
                            Switch(
                                checked = user?.deuxFacteursActif == true,
                                onCheckedChange = { viewModel.toggle2FA(it) }
                            )
                        }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                        ProfileNavRow(
                            icon = Icons.Default.Lock,
                            title = stringResource(R.string.gestion_consentements),
                            onClick = onNavigateToConsent
                        )
                    }
                }

                // Legal & About Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                        ProfileNavRow(
                            icon = Icons.Default.Description,
                            title = stringResource(R.string.cgu),
                            onClick = { onNavigateToLegal("cgu") }
                        )
                        HorizontalDivider()
                        ProfileNavRow(
                            icon = Icons.Default.PrivacyTip,
                            title = stringResource(R.string.confidentialite),
                            onClick = { onNavigateToLegal("confidentialite") }
                        )
                        HorizontalDivider()
                        ProfileNavRow(
                            icon = Icons.Default.Info,
                            title = stringResource(R.string.a_propos),
                            onClick = onNavigateToAbout
                        )
                        if (BuildConfig.DEBUG) {
                            HorizontalDivider()
                            ProfileNavRow(
                                icon = Icons.Default.Settings,
                                title = stringResource(R.string.parametres_titre),
                                onClick = onNavigateToSettings
                            )
                        }
                    }
                }

                // Logout and Delete Account
                Button(
                    onClick = { viewModel.logout(onLogout) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text(stringResource(R.string.deconnexion))
                }

                TextButton(
                    onClick = { showDeleteConfirmDialog = true },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(stringResource(R.string.supprimer_compte))
                }
            }
        }
    }

    if (showDeleteConfirmDialog) {
        var password by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showDeleteConfirmDialog = false },
            title = { Text(stringResource(R.string.supprimer_compte)) },
            text = {
                Column {
                    Text("Cette action est irréversible. Toutes vos données seront définitivement effacées.")
                    Spacer(modifier = Modifier.height(16.dp))
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(stringResource(R.string.mot_de_passe_label)) },
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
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
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(stringResource(R.string.confirmer))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteConfirmDialog = false },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(stringResource(R.string.annuler))
                }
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
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(16.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
                color = MaterialTheme.colorScheme.onSurface
            )
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
