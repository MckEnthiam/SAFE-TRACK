package com.safetrack.app.ui.screens.map

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import com.safetrack.app.R
import com.safetrack.app.ui.components.SafeTrackTopBar
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline

@Composable
fun MapScreen(
    viewModel: MapViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current

    // Initialize osmdroid configuration
    DisposableEffect(Unit) {
        Configuration.getInstance().userAgentValue = "SafeTrack/1.0"
        onDispose {}
    }

    var mapViewRef by remember { mutableStateOf<MapView?>(null) }

    Scaffold(
        topBar = {
            SafeTrackTopBar(title = stringResource(R.string.carte_titre))
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    state.myLocation?.let { loc ->
                        mapViewRef?.controller?.animateTo(GeoPoint(loc.latitude, loc.longitude))
                        mapViewRef?.controller?.setZoom(17.0)
                    }
                },
                modifier = Modifier.size(56.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.MyLocation,
                    contentDescription = stringResource(R.string.ma_position)
                )
            }
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            AndroidView(
                factory = { ctx ->
                    MapView(ctx).apply {
                        setTileSource(TileSourceFactory.MAPNIK)
                        setMultiTouchControls(true)
                        controller.setZoom(15.0)
                        controller.setCenter(GeoPoint(48.8566, 2.3522)) // Default Paris
                        mapViewRef = this
                    }
                },
                update = { mapView ->
                    mapView.overlays.clear()

                    // Add my location marker
                    state.myLocation?.let { loc ->
                        val myPoint = GeoPoint(loc.latitude, loc.longitude)
                        val marker = Marker(mapView).apply {
                            position = myPoint
                            title = "Ma position"
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                        }
                        mapView.overlays.add(marker)
                    }

                    // Add tracker markers
                    for (tracker in state.trackers) {
                        tracker.dernierePosition?.let { pos ->
                            val trackerPoint = GeoPoint(pos.latitude, pos.longitude)
                            val marker = Marker(mapView).apply {
                                position = trackerPoint
                                title = tracker.nom
                                snippet = "Statut: ${tracker.statut}"
                                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                            }
                            mapView.overlays.add(marker)
                        }
                    }

                    // Add alert trail if available
                    if (state.alertTrail.size > 1) {
                        val polyline = Polyline().apply {
                            outlinePaint.color = android.graphics.Color.RED
                            outlinePaint.strokeWidth = 6.0f
                            val geoPoints = state.alertTrail.map { GeoPoint(it.latitude, it.longitude) }
                            setPoints(geoPoints)
                        }
                        mapView.overlays.add(polyline)
                    }

                    mapView.invalidate()
                },
                modifier = Modifier.fillMaxSize()
            )

            // Location sharing toggle card
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
                ),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(16.dp)
                    .fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.partage_position),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Switch(
                        checked = state.isSharingLocation,
                        onCheckedChange = { viewModel.toggleLocationSharing() }
                    )
                }
            }
        }
    }
}
