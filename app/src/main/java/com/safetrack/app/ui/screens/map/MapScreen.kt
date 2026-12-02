package com.safetrack.app.ui.screens.map

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.safetrack.app.R
import com.safetrack.app.domain.model.Tracker
import com.safetrack.app.ui.components.MAP_ATTRIBUTION
import com.safetrack.app.ui.components.MapContent
import com.safetrack.app.ui.components.MapMarker
import com.safetrack.app.ui.components.MapZone
import com.safetrack.app.ui.components.SafeTrackMap
import com.safetrack.app.ui.components.SafeTrackMapController
import com.safetrack.app.ui.components.rememberPermissionRequester
import com.safetrack.app.ui.components.rememberResumeTick
import com.safetrack.app.util.Constants
import com.safetrack.app.util.HaversineUtil
import com.safetrack.app.util.toDisplayDate

private val TrackerArmed = Color(0xFFFF8F00)
private val TrackerOut = Color(0xFFD32F2F)
private val TrackerIdle = Color(0xFF78909C)

private fun trackerColor(tracker: Tracker): Color = when {
    tracker.statut == "hors_zone" -> TrackerOut
    tracker.arme -> TrackerArmed
    else -> TrackerIdle
}

private fun trackerStatus(tracker: Tracker): String = when {
    tracker.statut == "hors_zone" -> "Hors zone"
    tracker.arme -> "Surveillé"
    else -> "Non surveillé"
}

private fun formatDistance(meters: Double): String =
    if (meters < 1000) "${meters.toInt()} m" else String.format(java.util.Locale.FRANCE, "%.1f km", meters / 1000)

@Composable
fun MapScreen(
    onNavigateToTrackers: () -> Unit = {},
    viewModel: MapViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    val mapController = remember { SafeTrackMapController() }
    var mapReady by remember { mutableStateOf(false) }
    var centeredOnce by remember { mutableStateOf(false) }
    var selectedTrackerId by remember { mutableStateOf<String?>(null) }
    val requestPermissions = rememberPermissionRequester { viewModel.startLocation() }
    val resumeTick = rememberResumeTick()
    LaunchedEffect(resumeTick) { viewModel.startLocation() }

    // Centre la carte sur la première position connue
    LaunchedEffect(state.myLocation, mapReady) {
        val loc = state.myLocation
        if (!centeredOnce && loc != null && mapReady) {
            mapController.moveTo(loc.latitude, loc.longitude, 14.5)
            centeredOnce = true
        }
    }

    val primaryArgb = MaterialTheme.colorScheme.primary.toArgb()
    val located = state.trackers.filter { it.dernierePosition != null }
    val selected = located.firstOrNull { it.id == selectedTrackerId }

    // Les marges système (barre d'état, barre du bas) sont déjà appliquées par l'écran parent
    Surface(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize()) {
            val content = remember(state.trackers, state.alertTrail, state.myLocation, selectedTrackerId, primaryArgb) {
                val zones = mutableListOf<MapZone>()
                val markers = mutableListOf<MapMarker>()
                // Zones de surveillance
                for (tracker in state.trackers) {
                    val aLat = tracker.ancreLatitude
                    val aLon = tracker.ancreLongitude
                    val r = tracker.rayon
                    if (tracker.arme && aLat != null && aLon != null && r != null && r > 0) {
                        zones += MapZone(aLat, aLon, r, trackerColor(tracker).toArgb(), strokeDp = 2.5f)
                    }
                }
                // Ma position : halo de précision + pastille
                state.myLocation?.let { loc ->
                    if (loc.hasAccuracy() && loc.accuracy > 8f) {
                        zones += MapZone(loc.latitude, loc.longitude, loc.accuracy.toDouble(), primaryArgb, strokeDp = 1f)
                    }
                    markers += MapMarker("me", loc.latitude, loc.longitude, primaryArgb, radiusDp = 8f)
                }
                // Objets suivis (au-dessus du reste)
                for (tracker in state.trackers) {
                    val pos = tracker.dernierePosition ?: continue
                    markers += MapMarker(
                        id = tracker.id,
                        latitude = pos.latitude,
                        longitude = pos.longitude,
                        color = trackerColor(tracker).toArgb(),
                        radiusDp = if (tracker.id == selectedTrackerId) 14f else 11f,
                        innerDot = true
                    )
                }
                MapContent(markers = markers, zones = zones, trail = state.alertTrail.map { it.latitude to it.longitude })
            }
            SafeTrackMap(
                content = content,
                controller = mapController,
                initialLatitude = Constants.DEFAULT_MAP_LAT,
                initialLongitude = Constants.DEFAULT_MAP_LON,
                onMarkerClick = { id -> if (id != "me") selectedTrackerId = id },
                onMapClick = { selectedTrackerId = null },
                onReady = { mapReady = true },
                modifier = Modifier.fillMaxSize()
            )

            // ---------------------------------------------------------------- Bandeau d'état
            val alertActive = state.activeAlert != null
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = if (alertActive) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surface,
                contentColor = if (alertActive) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface,
                tonalElevation = 3.dp,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(start = 16.dp, end = 8.dp).heightIn(min = 52.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val loc = state.myLocation
                    when {
                        alertActive || !state.hasLocationPermission || loc != null -> Box(
                            Modifier.size(10.dp).background(
                                when {
                                    alertActive -> MaterialTheme.colorScheme.error
                                    !state.hasLocationPermission -> MaterialTheme.colorScheme.outline
                                    else -> MaterialTheme.colorScheme.primary
                                },
                                CircleShape
                            )
                        )
                        else -> CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    }
                    Column(modifier = Modifier.weight(1f).padding(vertical = 8.dp)) {
                        Text(
                            text = when {
                                alertActive -> "Alerte en cours"
                                !state.hasLocationPermission -> "Localisation non autorisée"
                                loc == null -> "Recherche de votre position…"
                                else -> stringResource(R.string.ma_position)
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        val detail: String? = when {
                            alertActive -> "Votre position est envoyée par SMS à vos contacts"
                            !state.hasLocationPermission -> "Autorisez-la pour vous situer sur la carte"
                            loc != null && loc.hasAccuracy() -> "Précision ±${loc.accuracy.toInt()} m"
                            else -> null
                        }
                        detail?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    }
                    if (!state.hasLocationPermission) {
                        TextButton(onClick = requestPermissions) { Text("Autoriser") }
                    }
                }
            }

            // ---------------------------------------------------------------- Bas de carte
            Column(
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    Text(
                        MAP_ATTRIBUTION,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                        modifier = Modifier
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                    Spacer(Modifier.weight(1f))
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        // Zoom
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 3.dp,
                            shadowElevation = 6.dp
                        ) {
                            Column {
                                IconButton(onClick = { mapController.zoomBy(1.0) }) {
                                    Icon(Icons.Default.Add, contentDescription = "Zoom avant")
                                }
                                HorizontalDivider(modifier = Modifier.width(48.dp))
                                IconButton(onClick = { mapController.zoomBy(-1.0) }) {
                                    Icon(Icons.Default.Remove, contentDescription = "Zoom arrière")
                                }
                            }
                        }
                        SmallFloatingActionButton(
                            onClick = onNavigateToTrackers,
                            containerColor = MaterialTheme.colorScheme.surface,
                            contentColor = MaterialTheme.colorScheme.primary
                        ) {
                            Icon(Icons.Default.GpsFixed, contentDescription = stringResource(R.string.trackers_titre))
                        }
                        FloatingActionButton(onClick = {
                            val loc = state.myLocation
                            if (loc == null) {
                                requestPermissions()
                            } else {
                                selectedTrackerId = null
                                mapController.animateTo(loc.latitude, loc.longitude, 15.5)
                            }
                        }) {
                            Icon(Icons.Default.MyLocation, contentDescription = stringResource(R.string.ma_position))
                        }
                    }
                }

                if (selected != null) {
                    val pos = selected.dernierePosition
                    ElevatedCard(
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(Modifier.size(14.dp).background(trackerColor(selected), CircleShape))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    selected.nom,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val me = state.myLocation
                                val distance = if (me != null && pos != null) {
                                    " • à " + formatDistance(
                                        HaversineUtil.distanceMeters(me.latitude, me.longitude, pos.latitude, pos.longitude)
                                    )
                                } else ""
                                Text(trackerStatus(selected) + distance, style = MaterialTheme.typography.bodyMedium)
                                if (pos != null) {
                                    Text(
                                        "Vu le ${pos.timestamp.toDisplayDate()}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            TextButton(onClick = onNavigateToTrackers) { Text("Gérer") }
                            IconButton(onClick = { selectedTrackerId = null }) {
                                Icon(Icons.Default.Close, contentDescription = "Fermer")
                            }
                        }
                    }
                } else if (located.isNotEmpty()) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(located, key = { it.id }) { tracker ->
                            ElevatedAssistChip(
                                onClick = {
                                    selectedTrackerId = tracker.id
                                    tracker.dernierePosition?.let {
                                        mapController.animateTo(it.latitude, it.longitude, 15.5)
                                    }
                                },
                                label = { Text(tracker.nom, maxLines = 1) },
                                leadingIcon = { Box(Modifier.size(10.dp).background(trackerColor(tracker), CircleShape)) }
                            )
                        }
                    }
                }
            }
        }
    }
}
