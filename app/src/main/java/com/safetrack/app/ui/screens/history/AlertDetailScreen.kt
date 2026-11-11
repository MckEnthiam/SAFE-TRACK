package com.safetrack.app.ui.screens.history

import android.media.MediaPlayer
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import com.safetrack.app.R
import com.safetrack.app.domain.model.Evidence
import com.safetrack.app.ui.components.LoadingState
import com.safetrack.app.ui.components.SafeTrackTopBar
import com.safetrack.app.ui.theme.SafeTrackRed
import com.safetrack.app.util.toDisplayDate
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline

@Composable
fun AlertDetailScreen(
    alertId: String,
    onBack: () -> Unit,
    viewModel: HistoryViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()

    LaunchedEffect(alertId) {
        viewModel.loadDetail(alertId)
    }

    Scaffold(
        topBar = {
            SafeTrackTopBar(
                title = stringResource(R.string.detail_alerte),
                onBackClick = onBack
            )
        }
    ) { paddingValues ->
        if (state.isLoading || state.selectedDetail == null) {
            LoadingState()
        } else {
            val detail = state.selectedDetail!!
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Info Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Alerte ${detail.alert.type.replaceFirstChar { it.uppercase() }}",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = SafeTrackRed
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Statut : ${detail.alert.statut}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = "Début : ${detail.alert.debuteLe.toDisplayDate()}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        detail.alert.termineeLe?.let {
                            Text(
                                text = "Fin : ${it.toDisplayDate()}",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }

                // Map showing the route
                if (detail.positions.isNotEmpty()) {
                    Text(
                        text = "Parcours GPS (${detail.positions.size} points)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Card(
                        modifier = Modifier.fillMaxWidth().height(220.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        AndroidView(
                            factory = { ctx ->
                                MapView(ctx).apply {
                                    setTileSource(TileSourceFactory.MAPNIK)
                                    setMultiTouchControls(true)
                                    val pts = detail.positions.map { GeoPoint(it.latitude, it.longitude) }
                                    if (pts.isNotEmpty()) {
                                        controller.setCenter(pts.first())
                                        controller.setZoom(16.0)
                                        val polyline = Polyline().apply {
                                            outlinePaint.color = android.graphics.Color.RED
                                            outlinePaint.strokeWidth = 6.0f
                                            setPoints(pts)
                                        }
                                        overlays.add(polyline)
                                        val startMarker = Marker(this).apply {
                                            position = pts.first()
                                            title = "Départ"
                                        }
                                        val endMarker = Marker(this).apply {
                                            position = pts.last()
                                            title = "Fin"
                                        }
                                        overlays.add(startMarker)
                                        overlays.add(endMarker)
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                // Evidence Section
                Text(
                    text = "Preuves audio (${detail.preuves.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                if (detail.preuves.isEmpty()) {
                    Text(
                        text = "Aucun enregistrement audio pour cette alerte.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    for (evidence in detail.preuves) {
                        EvidenceAudioPlayerCard(evidence = evidence)
                    }
                }

                // Notifications Section
                Text(
                    text = "Notifications envoyées (${detail.notifications.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                for (notif in detail.notifications) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp).fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = notif.contactNom.ifEmpty { "Contact" },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            SuggestionChip(
                                onClick = {},
                                label = { Text(notif.statut) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun EvidenceAudioPlayerCard(evidence: Evidence) {
    var isPlaying by remember { mutableStateOf(false) }
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            mediaPlayer?.release()
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp)
    ) {
        Row(
            modifier = Modifier.padding(12.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Enregistrement du ${evidence.creeLe.toDisplayDate()}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "Intégrité : ${evidence.statut}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            IconButton(
                onClick = {
                    if (isPlaying) {
                        mediaPlayer?.stop()
                        mediaPlayer?.release()
                        mediaPlayer = null
                        isPlaying = false
                    } else {
                        try {
                            mediaPlayer = MediaPlayer().apply {
                                setDataSource(evidence.cheminFichier)
                                prepare()
                                start()
                                setOnCompletionListener {
                                    isPlaying = false
                                }
                            }
                            isPlaying = true
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                    }
                },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                    contentDescription = if (isPlaying) "Arrêter" else "Écouter"
                )
            }
        }
    }
}
