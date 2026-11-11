package com.safetrack.app.ui.screens.authority

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.safetrack.app.ui.components.EmptyState
import com.safetrack.app.ui.components.SafeTrackTopBar

@Composable
fun AuthorityScreen(
    onBack: () -> Unit
) {
    Scaffold(
        topBar = {
            SafeTrackTopBar(
                title = "Demandes autorités",
                onBackClick = onBack
            )
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            EmptyState(
                title = "Aucune réquisition",
                description = "Les réquisitions judiciaires et demandes des services de secours s'afficheront ici en cas de procédure officielle."
            )
        }
    }
}
