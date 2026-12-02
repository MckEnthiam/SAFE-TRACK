package com.safetrack.app.ui.screens.tracker

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.safetrack.app.R
import com.safetrack.app.domain.model.Tracker
import com.safetrack.app.ui.components.EmptyState
import com.safetrack.app.ui.components.ErrorCard
import com.safetrack.app.ui.components.LoadingState
import com.safetrack.app.ui.components.SafeTrackTopBar
import com.safetrack.app.ui.theme.SafeTrackRed
import com.safetrack.app.util.Constants
import com.safetrack.app.util.HaversineUtil
import com.safetrack.app.util.toDisplayDate

private val TRACKER_TYPES = listOf("GPS", "Bluetooth", "GSM")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TrackerScreen(
    onBack: () -> Unit,
    viewModel: TrackerViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    var showAddDialog by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Tracker?>(null) }
    var arming by remember { mutableStateOf<Tracker?>(null) }
    var positioning by remember { mutableStateOf<Tracker?>(null) }
    var deleting by remember { mutableStateOf<Tracker?>(null) }
    var linking by remember { mutableStateOf<Tracker?>(null) }

    Scaffold(
        topBar = { SafeTrackTopBar(title = stringResource(R.string.trackers_titre), onBackClick = onBack) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { viewModel.clearMessages(); showAddDialog = true },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text(stringResource(R.string.ajouter_tracker)) }
            )
        }
    ) { paddingValues ->
        Column(Modifier.fillMaxSize().padding(paddingValues)) {
            if (state.isBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
            state.errorMessage?.let { ErrorCard(it) }
            state.infoMessage?.let {
                Card(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) { Text(it, modifier = Modifier.padding(16.dp)) }
            }
            when {
                state.isLoading -> LoadingState()
                state.trackers.isEmpty() -> EmptyState(
                    title = stringResource(R.string.aucun_tracker),
                    description = "Ajoutez un objet équipé d'un détecteur (vélo, moto, sac…). Armez sa surveillance : si l'objet quitte sa zone, vous êtes averti et l'événement est enregistré dans l'historique."
                )
                else -> LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(state.trackers, key = { it.id }) { tracker ->
                        TrackerItemCard(
                            tracker = tracker,
                            onArm = {
                                viewModel.clearMessages()
                                if (tracker.adresseBle != null) viewModel.armTracker(tracker, 0.0, false) else arming = tracker
                            },
                            onLink = { viewModel.clearMessages(); linking = tracker },
                            onUnlink = { viewModel.linkBluetooth(tracker, null) },
                            onDisarm = { viewModel.disarmTracker(tracker.id) },
                            onPosition = { viewModel.clearMessages(); positioning = tracker },
                            onSimulate = { viewModel.simulateSuspiciousMove(tracker) },
                            onEdit = { editing = tracker },
                            onDelete = { deleting = tracker }
                        )
                    }
                }
            }
        }
    }

    if (showAddDialog || editing != null) {
        val initial = editing
        var nom by remember(initial) { mutableStateOf(initial?.nom ?: "") }
        var type by remember(initial) { mutableStateOf(initial?.type ?: "GPS") }
        val close = { showAddDialog = false; editing = null }
        AlertDialog(
            onDismissRequest = close,
            title = { Text(if (initial == null) stringResource(R.string.ajouter_tracker) else stringResource(R.string.modifier_tracker)) },
            text = {
                Column {
                    OutlinedTextField(
                        value = nom,
                        onValueChange = { nom = it },
                        label = { Text(stringResource(R.string.nom_tracker_label)) },
                        placeholder = { Text("Ex : Moto, Sac à dos") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.type_tracker_label), style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TRACKER_TYPES.forEach { t ->
                            FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (initial == null) viewModel.addTracker(nom, type) { close() }
                    else viewModel.updateTracker(initial.id, nom, type) { close() }
                }, enabled = nom.isNotBlank()) { Text(stringResource(R.string.enregistrer)) }
            },
            dismissButton = { TextButton(onClick = close) { Text(stringResource(R.string.annuler)) } }
        )
    }

    arming?.let { t ->
        var rayon by remember { mutableStateOf(Constants.DEFAULT_TRACKER_RADIUS_M.toInt().toString()) }
        var useMyPosition by remember { mutableStateOf(t.dernierePosition == null) }
        AlertDialog(
            onDismissRequest = { arming = null },
            title = { Text("Surveiller « ${t.nom} »") },
            text = {
                Column {
                    Text("Vous serez averti si l'objet s'éloigne au-delà de ce rayon.", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = rayon,
                        onValueChange = { v -> rayon = v.filter { it.isDigit() }.take(5) },
                        label = { Text(stringResource(R.string.rayon_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = useMyPosition,
                            onCheckedChange = { useMyPosition = it },
                            enabled = t.dernierePosition != null
                        )
                        Text("Centrer la zone sur ma position actuelle", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val r = rayon.toDoubleOrNull() ?: Constants.DEFAULT_TRACKER_RADIUS_M
                    viewModel.armTracker(t, r, useMyPosition)
                    arming = null
                }) { Text(stringResource(R.string.arm_tracker)) }
            },
            dismissButton = { TextButton(onClick = { arming = null }) { Text(stringResource(R.string.annuler)) } }
        )
    }

    positioning?.let { t ->
        var lat by remember { mutableStateOf(t.dernierePosition?.latitude?.toString() ?: "") }
        var lon by remember { mutableStateOf(t.dernierePosition?.longitude?.toString() ?: "") }
        AlertDialog(
            onDismissRequest = { positioning = null },
            title = { Text("Position de « ${t.nom} »") },
            text = {
                Column {
                    Text(
                        "Saisissez la position transmise par le détecteur, ou utilisez celle du téléphone s'il se trouve à côté de l'objet.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { viewModel.reportMyPosition(t); positioning = null },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.MyLocation, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Utiliser la position du téléphone")
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = lat, onValueChange = { lat = it.replace(',', '.') },
                        label = { Text("Latitude") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = lon, onValueChange = { lon = it.replace(',', '.') },
                        label = { Text("Longitude") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                val la = lat.toDoubleOrNull()
                val lo = lon.toDoubleOrNull()
                Button(
                    onClick = { if (la != null && lo != null) viewModel.reportPosition(t, la, lo); positioning = null },
                    enabled = la != null && lo != null
                ) { Text(stringResource(R.string.enregistrer)) }
            },
            dismissButton = { TextButton(onClick = { positioning = null }) { Text(stringResource(R.string.annuler)) } }
        )
    }

    linking?.let { t ->
        BleLinkDialog(
            tracker = t,
            viewModel = viewModel,
            onDismiss = { viewModel.stopBleScan(); linking = null },
            onSelected = { address -> viewModel.linkBluetooth(t, address); linking = null }
        )
    }

    deleting?.let { t ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Supprimer « ${t.nom} » ?") },
            text = { Text("La surveillance de cet objet sera arrêtée. L'historique des alertes est conservé.") },
            confirmButton = {
                Button(
                    onClick = { viewModel.deleteTracker(t.id); deleting = null },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text(stringResource(R.string.supprimer)) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.annuler)) } }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TrackerItemCard(
    tracker: Tracker,
    onArm: () -> Unit,
    onLink: () -> Unit,
    onUnlink: () -> Unit,
    onDisarm: () -> Unit,
    onPosition: () -> Unit,
    onSimulate: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val outOfZone = tracker.statut == "hors_zone"
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = if (outOfZone) CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
        else CardDefaults.cardColors()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(tracker.nom, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("Signal : ${tracker.type}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                SuggestionChip(
                    onClick = {},
                    label = {
                        Text(
                            when {
                                outOfZone -> "HORS ZONE"
                                tracker.arme -> "Surveillé"
                                else -> "Non surveillé"
                            },
                            color = if (outOfZone) SafeTrackRed else MaterialTheme.colorScheme.onSurface
                        )
                    }
                )
            }

            val pos = tracker.dernierePosition
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (pos != null) {
                    val dist = if (tracker.ancreLatitude != null && tracker.ancreLongitude != null) {
                        " • à ${HaversineUtil.distanceMeters(tracker.ancreLatitude, tracker.ancreLongitude, pos.latitude, pos.longitude).toInt()} m du point d'ancrage"
                    } else ""
                    "Dernière position : ${pos.timestamp.toDisplayDate()}$dist"
                } else "Aucune position reçue",
                style = MaterialTheme.typography.bodySmall
            )
            if (tracker.arme && tracker.rayon != null) {
                Text("Rayon autorisé : ${tracker.rayon.toInt()} m", style = MaterialTheme.typography.bodySmall)
            }
            if (tracker.isBluetooth) {
                Text(
                    text = tracker.adresseBle?.let { "Balise associée : $it" }
                        ?: "Aucune balise associée : approchez la balise Bluetooth et touchez « Associer ».",
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val needsBeacon = tracker.isBluetooth && tracker.adresseBle == null
                if (needsBeacon) {
                    Button(onClick = onLink) {
                        Icon(Icons.Default.Bluetooth, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Associer")
                    }
                } else if (tracker.arme) {
                    FilledTonalButton(onClick = onDisarm) { Text(stringResource(R.string.disarm_tracker)) }
                } else {
                    Button(onClick = onArm) { Text(stringResource(R.string.arm_tracker)) }
                }
                if (tracker.adresseBle != null) {
                    OutlinedButton(onClick = onUnlink) { Text("Dissocier") }
                } else if (!tracker.isBluetooth) {
                    OutlinedButton(onClick = onPosition) {
                        Icon(Icons.Default.LocationOn, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Position")
                    }
                }
                if (tracker.arme) {
                    OutlinedButton(onClick = onSimulate) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Simuler un vol")
                    }
                }
                IconButton(onClick = onEdit) { Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.modifier)) }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.supprimer), tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}


/** Recherche des balises Bluetooth à proximité pour en associer une au tracker. */
@Composable
private fun BleLinkDialog(
    tracker: Tracker,
    viewModel: TrackerViewModel,
    onDismiss: () -> Unit,
    onSelected: (String) -> Unit
) {
    val devices by viewModel.bleDevices.collectAsState()
    val status by viewModel.bleStatus.collectAsState()
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { viewModel.startBleScan() }

    LaunchedEffect(Unit) {
        // Demande les autorisations Bluetooth si nécessaire, puis lance la recherche
        permissionLauncher.launch(viewModel.blePermissions.toTypedArray())
    }
    DisposableEffect(Unit) { onDispose { viewModel.stopBleScan() } }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Associer une balise à « ${tracker.nom} »") },
        text = {
            Column {
                Text(
                    "Placez la balise tout près du téléphone : elle apparaît en tête de liste (signal le plus fort).",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(8.dp))
                val message = status
                if (message != null) {
                    Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = { permissionLauncher.launch(viewModel.blePermissions.toTypedArray()) }) {
                        Text("Réessayer")
                    }
                } else {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (devices.isEmpty()) {
                        Text("Recherche en cours…", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
                    }
                    LazyColumn(modifier = Modifier.heightIn(max = 280.dp)) {
                        items(devices, key = { it.address }) { device ->
                            TextButton(onClick = { onSelected(device.address) }, modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.fillMaxWidth()) {
                                    Text(device.name ?: "Balise sans nom", fontWeight = FontWeight.Medium)
                                    Text(
                                        "${device.address} • signal ${device.rssi} dBm",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.annuler)) } }
    )
}
