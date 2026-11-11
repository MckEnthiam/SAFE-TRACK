package com.safetrack.app.ui.screens.settings

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import com.safetrack.app.R
import com.safetrack.app.data.datastore.SessionManager
import com.safetrack.app.ui.components.SafeTrackTopBar
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val sessionManager: SessionManager
) : ViewModel() {
    fun getServerUrl(): String = sessionManager.getServerUrl()
    fun setServerUrl(url: String) = sessionManager.setServerUrl(url)
}

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    var serverUrl by remember { mutableStateOf(viewModel.getServerUrl()) }
    var saved by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            SafeTrackTopBar(
                title = stringResource(R.string.parametres_titre),
                onBackClick = onBack
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(R.string.url_serveur_description),
                style = MaterialTheme.typography.bodyMedium
            )

            OutlinedTextField(
                value = serverUrl,
                onValueChange = {
                    serverUrl = it
                    saved = false
                },
                label = { Text(stringResource(R.string.url_serveur)) },
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
                singleLine = true
            )

            if (saved) {
                Text(
                    text = "URL mise à jour avec succès",
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Button(
                onClick = {
                    viewModel.setServerUrl(serverUrl.trim())
                    saved = true
                },
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Text(stringResource(R.string.enregistrer))
            }
        }
    }
}
