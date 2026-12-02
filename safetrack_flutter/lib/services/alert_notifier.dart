import 'dart:async';
import 'dart:io';

import '../core/format.dart';
import '../data/database.dart';
import '../data/models.dart';
import '../data/repositories.dart';
import '../platform/native_bridge.dart';

/// Compose et envoie les SMS d'alerte aux contacts de confiance, en respectant les droits
/// choisis pour chacun (alertes, position, preuves). Chaque envoi est tracé dans l'historique.
///
/// Android : envoi direct et automatique par le réseau GSM (sans Internet).
/// iOS : Apple interdit l'envoi automatique ; l'app Messages s'ouvre pré-remplie avec tous les contacts.
class AlertNotifier {
  AlertNotifier(this.db, this.native, this.contacts) {
    _statusSub = native.smsStatus.listen((s) {
      db.update('notification', s.id, {'statut': s.ok ? 'envoyee' : 'echouee'});
    });
  }

  final AppDatabase db;
  final NativeBridge native;
  final ContactRepository contacts;
  // ignore: unused_field
  late final StreamSubscription _statusSub;

  Future<List<Contact>> _activeContacts(String userId) async {
    final rows = await db.query('SELECT * FROM contact_confiance WHERE utilisateurId = ? ORDER BY nom', [userId]);
    return rows.map(Contact.fromRow).where((c) => c.isActive).toList();
  }

  Future<String> _userName(String userId) async {
    final rows = await db.query('SELECT nom FROM utilisateur WHERE id = ?', [userId]);
    final nom = rows.isEmpty ? '' : (rows.first['nom'] as String? ?? '');
    return nom.trim().isEmpty ? 'Un utilisateur SafeTrack' : nom.trim();
  }

  String _location(double? lat, double? lon, double? accuracy) {
    if (lat == null || lon == null) {
      return "Position GPS en cours d'acquisition, elle vous sera envoyee des que possible.";
    }
    final acc = accuracy != null ? ' (precision ~${accuracy.round()} m)' : '';
    return 'Position a ${displayTime(DateTime.now())} : ${mapsLink(lat, lon)}$acc';
  }

  /// Premier message de l'alerte. Retourne le nombre de SMS remis au système.
  Future<int> notifyStart(Alert alert, double? lat, double? lon, double? accuracy) async {
    final name = await _userName(alert.utilisateurId);
    final messages = <Contact, String>{};
    for (final c in await _activeContacts(alert.utilisateurId)) {
      if (!c.droitAlertes && !c.droitPosition) continue;
      final sb = StringBuffer(
          "ALERTE SafeTrack : $name a declenche une alerte (${alertTypeLabel(alert.type)}) et a peut-etre besoin d'aide. ");
      if (c.droitPosition) {
        sb.write(_location(lat, lon, accuracy));
        sb.write(' Vous recevrez sa position reguliere tant que l\'alerte est active.');
      } else {
        sb.write('Essayez de le/la joindre immediatement.');
      }
      messages[c] = sb.toString();
    }
    return _dispatch(alert.id, 'debut', messages, urgent: true);
  }

  Future<int> notifyPosition(Alert alert, double lat, double lon, double? accuracy) async {
    // iOS : chaque envoi demande une validation manuelle, on n'envoie donc pas de mises à jour périodiques.
    if (Platform.isIOS) return 0;
    final name = await _userName(alert.utilisateurId);
    final messages = <Contact, String>{
      for (final c in await _activeContacts(alert.utilisateurId))
        if (c.droitPosition)
          c: 'SafeTrack - mise a jour, alerte de $name toujours active. ${_location(lat, lon, accuracy)}'
    };
    return _dispatch(alert.id, 'position', messages);
  }

  Future<int> notifyEnd(Alert alert, int evidenceCount, double? lat, double? lon) async {
    final name = await _userName(alert.utilisateurId);
    final messages = <Contact, String>{};
    for (final c in await _activeContacts(alert.utilisateurId)) {
      if (!c.droitAlertes && !c.droitPosition) continue;
      final sb = StringBuffer("SafeTrack : $name a mis fin a l'alerte et se declare en securite.");
      if (c.droitPosition && lat != null && lon != null) sb.write(' Derniere position : ${mapsLink(lat, lon)}');
      if (c.droitPreuves && evidenceCount > 0) {
        sb.write(' $evidenceCount enregistrement(s) audio ont ete conserves comme preuves, chiffres sur son telephone.');
      }
      messages[c] = sb.toString();
    }
    return _dispatch(alert.id, 'fin', messages);
  }

  /// Notification locale (sans SMS), ex. alerte d'un objet suivi destinée à l'utilisateur.
  Future<void> recordLocal(String alertId, String type, String label) => db.insert('notification', {
        'id': newId(),
        'alerteId': alertId,
        'contactId': null,
        'contactNom': label,
        'type': type,
        'canal': 'locale',
        'statut': 'envoyee',
        'envoyeeLe': nowIso(),
      });

  /// SMS de test. Retourne (envoyés, total).
  Future<(int, int)> sendTest(String userId) async {
    final name = await _userName(userId);
    final list = (await _activeContacts(userId)).where((c) => c.droitAlertes || c.droitPosition).toList();
    final msg = 'SafeTrack (TEST) : $name vous a designe comme contact de confiance. '
        "Ceci est un message de test, aucune action n'est requise.";
    if (list.isEmpty) return (0, 0);
    if (Platform.isIOS) {
      final r = await native.composeSms(list.map((c) => c.telephone).toList(), msg);
      return (r == 'sent' ? list.length : 0, list.length);
    }
    var ok = 0;
    for (final c in list) {
      if (await native.sendSms(c.telephone, msg)) ok++;
    }
    return (ok, list.length);
  }

  Future<int> _dispatch(String alertId, String type, Map<Contact, String> messages, {bool urgent = false}) async {
    if (messages.isEmpty) return 0;
    if (Platform.isIOS) return _dispatchIos(alertId, type, messages);

    var sent = 0;
    for (final entry in messages.entries) {
      final c = entry.key;
      // La ligne est créée « en cours » ; le statut réel arrive du réseau (envoyée / échouée).
      final id = newId();
      await db.insert('notification', {
        'id': id,
        'alerteId': alertId,
        'contactId': c.id,
        'contactNom': c.nom,
        'type': type,
        'canal': 'sms',
        'statut': 'en_cours',
        'envoyeeLe': nowIso(),
      });
      final ok = await native.sendSms(c.telephone, entry.value, trackingId: id);
      if (ok) {
        sent++;
      } else {
        await db.update('notification', id, {'statut': 'echouee'});
      }
    }
    return sent;
  }

  /// iOS : un seul écran Messages avec tous les destinataires (texte du contact le plus informé).
  Future<int> _dispatchIos(String alertId, String type, Map<Contact, String> messages) async {
    final body = messages.values.reduce((a, b) => a.length >= b.length ? a : b);
    final result = await native.composeSms(messages.keys.map((c) => c.telephone).toList(), body);
    final statut = result == 'sent' ? 'envoyee' : 'echouee';
    for (final c in messages.keys) {
      await db.insert('notification', {
        'id': newId(),
        'alerteId': alertId,
        'contactId': c.id,
        'contactNom': c.nom,
        'type': type,
        'canal': 'sms',
        'statut': statut,
        'envoyeeLe': nowIso(),
      });
    }
    return result == 'sent' ? messages.length : 0;
  }
}
