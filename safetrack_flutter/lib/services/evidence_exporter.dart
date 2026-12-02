import 'dart:convert';
import 'dart:io';

import 'package:archive/archive.dart';
import 'package:path_provider/path_provider.dart';

import '../core/format.dart';
import '../data/database.dart';
import '../data/models.dart';
import '../data/repositories.dart';
import '../data/settings.dart';
import '../security/evidence_crypto.dart';

class ExportResult {
  final File file;
  final int audioCount;
  final bool integrityOk;
  ExportResult(this.file, this.audioCount, this.integrityOk);
}

/// Constitue un « dossier de preuves » pour une alerte, destiné aux autorités ou à un contact :
///  - rapport.txt : informations de l'alerte, chronologie, notifications envoyées
///  - positions.csv : trajet GPS horodaté
///  - audio/*.m4a : enregistrements déchiffrés, intégrité SHA-256 vérifiée
///  - empreintes.sha256 : contrôle que rien n'a été modifié (sha256sum -c)
/// Chaque export est consigné dans le journal d'audit (cadre contrôlé).
class EvidenceExporter {
  EvidenceExporter(this.db, this.settings, this.alerts, this.crypto);

  final AppDatabase db;
  final Settings settings;
  final AlertRepository alerts;
  final EvidenceCrypto crypto;

  Future<ExportResult> exportAlert(String alertId, String reason) async {
    final userId = settings.userId ?? (throw AppError('Session expirée'));
    final alert = await alerts.byId(alertId) ?? (throw AppError('Alerte introuvable'));
    require(alert.utilisateurId == userId, 'Accès refusé');
    final userRows = await db.query('SELECT * FROM utilisateur WHERE id = ?', [userId]);
    final user = userRows.isEmpty ? null : User.fromRow(userRows.first);
    final positions = await alerts.positions(alertId);
    final evidence = await alerts.evidence(alertId);
    final notifications = await alerts.notifications(alertId);
    Tracker? tracker;
    if (alert.trackerId != null) {
      final t = await db.query('SELECT * FROM tracker_objet WHERE id = ?', [alert.trackerId]);
      if (t.isNotEmpty) tracker = Tracker.fromRow(t.first);
    }

    final archive = Archive();
    final hashes = StringBuffer();
    final integrity = <String>[];
    var allOk = true;
    var audioCount = 0;

    // Audio déchiffré + vérification d'intégrité
    for (var i = 0; i < evidence.length; i++) {
      final e = evidence[i];
      final stamp = e.creeLe.length >= 19 ? e.creeLe.substring(0, 19).replaceAll(':', '-') : e.creeLe;
      final name = 'audio/segment_${(i + 1).toString().padLeft(2, '0')}_$stamp.m4a';
      String status;
      try {
        final f = File(e.cheminFichier);
        if (!await f.exists()) throw StateError('fichier manquant');
        final bytes = e.estChiffree ? await crypto.decrypt(f, e.vecteurInit) : await f.readAsBytes();
        final ok = EvidenceCrypto.sha256Hex(bytes).toLowerCase() == e.hashIntegrite.toLowerCase();
        archive.addFile(ArchiveFile(name, bytes.length, bytes));
        hashes.writeln('${e.hashIntegrite}  $name');
        audioCount++;
        status = ok ? 'INTEGRE' : 'ALTERE';
      } catch (ex) {
        status = 'ILLISIBLE ($ex)';
      }
      if (status != 'INTEGRE') allOk = false;
      integrity.add('  - $name : $status (SHA-256 ${e.hashIntegrite}, enregistré le ${displayDate(e.creeLe)})');
    }

    // Positions
    final csv = StringBuffer('horodatage_utc,latitude,longitude,precision_m,lien\n');
    for (final p in positions) {
      csv.writeln('${p.horodatage},${p.latitude},${p.longitude},${p.precision ?? ''},${mapsLink(p.latitude, p.longitude)}');
    }
    final csvBytes = utf8.encode(csv.toString());
    archive.addFile(ArchiveFile('positions.csv', csvBytes.length, csvBytes));
    hashes.writeln('${EvidenceCrypto.sha256Hex(csvBytes)}  positions.csv');

    // Rapport
    final why = reason.trim().isEmpty ? 'non précisé' : reason.trim();
    final r = StringBuffer()
      ..writeln('DOSSIER DE PREUVES - SafeTrack')
      ..writeln('==============================')
      ..writeln()
      ..writeln('Généré le          : ${displayDate(nowIso())} (heure du téléphone)')
      ..writeln("Motif de l'export  : $why")
      ..writeln()
      ..writeln('PERSONNE CONCERNÉE')
      ..writeln('  Nom       : ${user?.nom ?? '-'}')
      ..writeln('  E-mail    : ${user?.email ?? '-'}')
      ..writeln('  Téléphone : ${user?.telephone ?? '-'}')
      ..writeln()
      ..writeln('ALERTE')
      ..writeln('  Identifiant    : ${alert.id}')
      ..writeln('  Type           : ${alertTypeLabel(alert.type)} (déclenchement ${alert.modeDeclenchement})')
      ..writeln('  Début          : ${displayDate(alert.dateDebut)}  [${alert.dateDebut}]')
      ..writeln('  Fin            : ${alert.dateFin != null ? '${displayDate(alert.dateFin)}  [${alert.dateFin}]' : 'en cours'}');
    if (tracker != null) r.writeln('  Objet concerné : ${tracker.nom} (${tracker.typeSignal})');
    if (alert.latitude != null && alert.longitude != null) {
      r.writeln('  Position initiale : ${mapsLink(alert.latitude!, alert.longitude!)}');
    }
    if (positions.isNotEmpty) {
      final l = positions.last;
      r.writeln('  Dernière position : ${mapsLink(l.latitude, l.longitude)} à ${displayDate(l.horodatage)}');
    }
    r
      ..writeln('  Nombre de positions GPS : ${positions.length}')
      ..writeln()
      ..writeln('PREUVES AUDIO (${evidence.length})')
      ..writeln('  Stockage : chiffré sur le téléphone (${EvidenceCrypto.algorithm}, clé dans le coffre sécurisé du téléphone)');
    if (integrity.isEmpty) {
      r.writeln('  Aucun enregistrement.');
    } else {
      integrity.forEach(r.writeln);
    }
    r
      ..writeln()
      ..writeln('NOTIFICATIONS ENVOYÉES (${notifications.length})');
    for (final n in notifications) {
      r.writeln('  - ${displayDate(n.envoyeeLe)} : ${n.type} -> ${n.contactNom} via ${n.canal} (${n.statut})');
    }
    r
      ..writeln()
      ..writeln('VÉRIFICATION')
      ..writeln('  Les empreintes SHA-256 de chaque fichier figurent dans empreintes.sha256.')
      ..writeln('  Contrôle : sha256sum -c empreintes.sha256')
      ..writeln("  Résultat global de l'intégrité : ${allOk ? 'CONFORME' : 'ANOMALIE DÉTECTÉE'}");
    final reportBytes = utf8.encode(r.toString());
    archive.addFile(ArchiveFile('rapport.txt', reportBytes.length, reportBytes));
    final hashBytes = utf8.encode(hashes.toString());
    archive.addFile(ArchiveFile('empreintes.sha256', hashBytes.length, hashBytes));

    final dir = Directory('${(await getTemporaryDirectory()).path}/exports');
    await dir.create(recursive: true);
    await for (final f in dir.list()) {
      if (f is File && f.uri.pathSegments.last.startsWith('dossier_')) await f.delete();
    }
    final date = alert.dateDebut.length >= 10 ? alert.dateDebut.substring(0, 10) : alert.dateDebut;
    final zip = File('${dir.path}/dossier_preuves_${date}_${alertId.substring(0, 8)}.zip');
    await zip.writeAsBytes(ZipEncoder().encodeBytes(archive), flush: true);

    await db.insert('journal_audit', {
      'id': newId(),
      'utilisateurId': userId,
      'action': 'export_preuves',
      'details': 'Alerte du ${displayDate(alert.dateDebut)} (${alertTypeLabel(alert.type)}) - $audioCount audio - motif : $why',
      'date': nowIso(),
    });
    return ExportResult(zip, audioCount, allOk);
  }

  /// Déchiffre un enregistrement dans le cache pour l'écoute. Retourne le fichier et l'intégrité.
  Future<(File, bool)> decryptForPlayback(Evidence e) async {
    final out = File('${(await getTemporaryDirectory()).path}/playback/${e.id}.m4a');
    final src = File(e.cheminFichier);
    if (e.estChiffree) {
      final ok = await crypto.decryptTo(src, e.vecteurInit, e.hashIntegrite, out);
      return (out, ok);
    }
    await out.parent.create(recursive: true);
    await src.copy(out.path);
    final ok = EvidenceCrypto.sha256Hex(await out.readAsBytes()).toLowerCase() == e.hashIntegrite.toLowerCase();
    return (out, ok);
  }

  Future<void> clearPlaybackCache() async {
    final dir = Directory('${(await getTemporaryDirectory()).path}/playback');
    if (await dir.exists()) await dir.delete(recursive: true);
  }
}
