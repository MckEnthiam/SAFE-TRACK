package com.safetrack.app.ui.screens.history

import android.media.MediaPlayer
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import com.safetrack.app.R
import com.safetrack.app.domain.model.Evidence
import com.safetrack.app.ui.components.ErrorCard
import com.safetrack.app.ui.components.LoadingState
import com.safetrack.app.ui.components.SafeTrackTopBar
import com.safetrack.app.ui.theme.SafeTrackRed
import com.safetrack.app.util.ShareUtil
import com.safetrack.app.util.alertStatusLabel
import com.safetrack.app.util.alertTypeLabel
import com.safetrack.app.util.toDisplayDate
import kotlinx.coroutines.launch
import com.safetrack.app.ui.components.MapContent
import com.safetrack.app.ui.components.MapMarker
import com.safetrack.app.ui.components.SafeTrackMap
import com.safetrack.app.ui.components.SafeTrackMapController

@Composable
fun AlertDetailScreen(
    alertId: String,
    onBack: () -> Unit,
    viewModel: HistoryViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    var showExport by remember { mutableStateOf(false) }

    LaunchedEffect(alertId) { viewModel.loadDetail(alertId) }

    // Ouvre la feuille de partage dès que le dossier est prêt
    LaunchedEffect(state.exportedFile) {
        state.exportedFile?.let { file ->
            ShareUtil.shareFile(
                context, file, "application/zip", "Dossier de preuves SafeTrack",
                state.contactsWithEvidenceRight.map { "${it.nom} (${it.telephone})" }
            )
            viewModel.consumeExport()
        }
    }

    Scaffold(
        topBar = { SafeTrackTopBar(title = stringResource(R.string.detail_alerte), onBackClick = onBack) }
    ) { paddingValues ->
        val detail = state.selectedDetail
        if (detail == null) {
            Box(Modifier.padding(paddingValues)) {
                state.errorMessage?.let { ErrorCard(it) } ?: LoadingState()
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(alertTypeLabel(detail.alert.type), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = SafeTrackRed)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Statut : ${alertStatusLabel(detail.alert.statut)} • déclenchement ${detail.alert.modeDeclenchement}", style = MaterialTheme.typography.bodyMedium)
                        Text("Début : ${detail.alert.debuteLe.toDisplayDate()}", style = MaterialTheme.typography.bodyMedium)
                        detail.alert.termineeLe?.let { Text("Fin : ${it.toDisplayDate()}", style = MaterialTheme.typography.bodyMedium) }
                    }
                }

                state.errorMessage?.let { ErrorCard(it) }

                if (detail.positions.isNotEmpty()) {
                    Text("Parcours GPS (${detail.positions.size} points)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Card(modifier = Modifier.fillMaxWidth().height(240.dp), shape = RoundedCornerShape(12.dp)) {
                        val pts = remember(detail.positions.size) { detail.positions.map { it.latitude to it.longitude } }
                        val mapController = remember { SafeTrackMapController() }
                        var mapReady by remember { mutableStateOf(false) }
                        val fitPadding = with(androidx.compose.ui.platform.LocalDensity.current) { 40.dp.roundToPx() }
                        LaunchedEffect(mapReady, pts.size) {
                            if (mapReady) mapController.fit(pts, fitPadding)
                        }
                        val content = remember(pts) {
                            // Départ en vert, dernière position en rouge
                            val markers = buildList {
                                add(MapMarker("depart", pts.first().first, pts.first().second, 0xFF2E7D32.toInt(), 10f, innerDot = true))
                                if (pts.size > 1) add(MapMarker("fin", pts.last().first, pts.last().second, 0xFFD32F2F.toInt(), 10f, innerDot = true))
                            }
                            MapContent(markers = markers, trail = pts)
                        }
                        SafeTrackMap(
                            content = content,
                            controller = mapController,
                            initialLatitude = pts.first().first,
                            initialLongitude = pts.first().second,
                            initialZoom = 15.0,
                            onReady = { mapReady = true },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                Text("Preuves audio (${detail.preuves.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (detail.preuves.isEmpty()) {
                    Text("Aucun enregistrement audio pour cette alerte.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    detail.preuves.forEach { evidence ->
                        EvidenceAudioPlayerCard(
                            evidence = evidence,
                            integrity = state.integrity[evidence.id],
                            prepare = { viewModel.preparePlayback(it) }
                        )
                    }
                }

                if (detail.preuves.isNotEmpty() || detail.positions.isNotEmpty()) {
                    Button(
                        onClick = { showExport = true },
                        enabled = !state.isExporting,
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        if (state.isExporting) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), color = MaterialTheme.colorScheme.onPrimary)
                        } else {
                            Icon(Icons.Default.Share, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Exporter le dossier de preuves")
                        }
                    }
                    state.exportMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
                }

                Text("Notifications (${detail.notifications.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                detail.notifications.forEach { notif ->
                    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp)) {
                        Row(
                            modifier = Modifier.padding(12.dp).fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(notif.contactNom.ifEmpty { "Contact" }, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text(
                                    "${notifTypeLabel(notif.type)} • ${notif.canal.uppercase()} • ${notif.envoyeeLe.toDisplayDate()}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            SuggestionChip(onClick = {}, label = {
                                    Text(
                                        when (notif.statut) {
                                            "envoyee" -> "Envoyée"
                                            "en_cours" -> "En cours"
                                            else -> "Échec"
                                        }
                                    )
                                })
                        }
                    }
                }
            }
        }
    }

    if (showExport) {
        ExportEvidenceDialog(
            onDismiss = { showExport = false },
            onConfirm = { pwd, reason ->
                showExport = false
                viewModel.exportEvidence(alertId, pwd, reason)
            }
        )
    }
}

private fun notifTypeLabel(type: String) = when (type) {
    "debut" -> "Début d'alerte"
    "position" -> "Mise à jour position"
    "fin" -> "Fin d'alerte"
    "tracker" -> "Alerte objet"
    else -> type
}

/** Export contrôlé : nouvelle saisie du mot de passe + motif consigné dans le journal d'audit. */
@Composable
fun ExportEvidenceDialog(onDismiss: () -> Unit, onConfirm: (String, String) -> Unit) {
    var password by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Exporter les preuves") },
        text = {
            Column {
                Text(
                    "Le dossier (rapport, trajet GPS, audios déchiffrés et empreintes SHA-256) pourra être transmis aux autorités ou à un contact autorisé. Cette action est enregistrée dans le journal.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Motif / destinataire (ex : plainte commissariat)") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(stringResource(R.string.mot_de_passe_label)) },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(password, reason) }, enabled = password.isNotBlank()) { Text("Générer") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.annuler)) } }
    )
}

@Composable
fun EvidenceAudioPlayerCard(
    evidence: Evidence,
    integrity: Boolean?,
    prepare: suspend (Evidence) -> java.io.File?
) {
    var isPlaying by remember { mutableStateOf(false) }
    var isPreparing by remember { mutableStateOf(false) }
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    val scope = rememberCoroutineScope()

    DisposableEffect(Unit) {
        onDispose { mediaPlayer?.release() }
    }

    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp)) {
        Row(
            modifier = Modifier.padding(12.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Enregistrement du ${evidence.creeLe.toDisplayDate()}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = when (integrity) {
                            true -> "${evidence.algorithme} • intégrité vérifiée"
                            false -> "${evidence.algorithme} • INTÉGRITÉ NON CONFIRMÉE"
                            null -> "${evidence.algorithme} • SHA-256 ${evidence.hashIntegrite.take(12)}…"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (integrity == false) Color(0xFFC62828) else MaterialTheme.colorScheme.primary
                    )
                }
            }

            IconButton(
                onClick = {
                    if (isPlaying) {
                        mediaPlayer?.stop(); mediaPlayer?.release(); mediaPlayer = null; isPlaying = false
                    } else if (!isPreparing) {
                        isPreparing = true
                        scope.launch {
                            val file = prepare(evidence)
                            isPreparing = false
                            if (file != null) {
                                try {
                                    mediaPlayer = MediaPlayer().apply {
                                        setDataSource(file.absolutePath)
                                        prepare()
                                        start()
                                        setOnCompletionListener { isPlaying = false; file.delete() }
                                    }
                                    isPlaying = true
                                } catch (e: Exception) {
                                    e.printStackTrace()
                                }
                            }
                        }
                    }
                },
                modifier = Modifier.size(48.dp)
            ) {
                if (isPreparing) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp))
                } else {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Arrêter" else "Écouter"
                    )
                }
            }
        }
    }
}
