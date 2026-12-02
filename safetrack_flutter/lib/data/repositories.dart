import 'dart:convert';
import 'dart:io';

import 'package:path_provider/path_provider.dart';
import 'package:uuid/uuid.dart';

import '../core/constants.dart';
import '../core/format.dart';
import '../security/password_hasher.dart';
import '../security/totp.dart';
import 'database.dart';
import 'models.dart';
import 'settings.dart';

const _uuid = Uuid();
String newId() => _uuid.v4();

/// Erreur affichable telle quelle à l'utilisateur.
class AppError implements Exception {
  final String message;
  AppError(this.message);
  @override
  String toString() => message;
}

void require(bool condition, String message) {
  if (!condition) throw AppError(message);
}

/// Base commune : accès à la session et journal d'audit.
abstract class _Repo {
  _Repo(this.db, this.settings);
  final AppDatabase db;
  final Settings settings;

  String requireUserId() => settings.userId ?? (throw AppError('Session expirée, reconnectez-vous'));

  Future<void> audit(String userId, String action, String details) async {
    try {
      await db.insert('journal_audit', {
        'id': newId(),
        'utilisateurId': userId,
        'action': action,
        'details': details,
        'date': nowIso(),
      });
    } catch (_) {}
  }
}

// ====================================================================== Authentification

sealed class LoginResult {}

class LoginSuccess extends LoginResult {
  final String userId;
  LoginSuccess(this.userId);
}

class LoginRequires2FA extends LoginResult {
  final String email;
  LoginRequires2FA(this.email);
}

/// Authentification 100 % locale : comptes dans la base chiffrée, mots de passe hachés (PBKDF2),
/// 2FA en TOTP, blocage progressif après 5 essais ratés.
class AuthRepository extends _Repo {
  AuthRepository(super.db, super.settings);

  static final _emailRegex = RegExp(r'^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$');

  Future<User?> _byEmail(String email) async {
    final rows = await db.query('SELECT * FROM utilisateur WHERE lower(email) = lower(?) LIMIT 1', [email.trim()]);
    return rows.isEmpty ? null : User.fromRow(rows.first);
  }

  Future<User?> _byId(String id) async {
    final rows = await db.query('SELECT * FROM utilisateur WHERE id = ?', [id]);
    return rows.isEmpty ? null : User.fromRow(rows.first);
  }

  void _checkNotLocked(String userId) {
    final remaining = settings.lockRemainingSeconds(userId);
    if (remaining > 0) {
      final text = remaining >= 60 ? '${(remaining + 59) ~/ 60} min' : '$remaining s';
      throw AppError('Trop de tentatives. Réessayez dans $text.');
    }
  }

  Future<LoginResult> login(String email, String password) async {
    final user = await _byEmail(email) ??
        (throw AppError('Aucun compte avec cet e-mail sur ce téléphone. Créez un compte.'));
    _checkNotLocked(user.id);
    if (!await PasswordHasher.verify(password, user.sel, user.motDePasseHash)) {
      settings.registerFailure(user.id);
      await audit(user.id, 'connexion_echec', 'Mot de passe incorrect');
      throw AppError('Mot de passe incorrect');
    }
    settings.clearFailures(user.id);
    if (user.deuxFacteursActif && user.secretTotp != null) return LoginRequires2FA(user.email);
    settings.openSession(user.id);
    await audit(user.id, 'connexion', 'Connexion réussie');
    return LoginSuccess(user.id);
  }

  /// Crée le compte et retourne le code de récupération (affiché une seule fois).
  Future<String> register(String nom, String email, String telephone, String password) async {
    final cleanEmail = email.trim().toLowerCase();
    require(nom.trim().isNotEmpty, 'Le nom est obligatoire');
    require(_emailRegex.hasMatch(cleanEmail), 'Adresse e-mail invalide');
    require(password.length >= K.minPasswordLength,
        'Le mot de passe doit comporter au moins ${K.minPasswordLength} caractères');
    if (await _byEmail(cleanEmail) != null) {
      throw AppError('Un compte existe déjà avec cet e-mail sur ce téléphone');
    }
    final salt = PasswordHasher.newSalt();
    final recovery = PasswordHasher.newRecoveryCode();
    final user = User(
      id: newId(),
      nom: nom.trim(),
      email: cleanEmail,
      telephone: telephone.trim().isEmpty ? null : telephone.trim(),
      motDePasseHash: await PasswordHasher.hash(password, salt),
      sel: salt,
      codeRecuperationHash: await PasswordHasher.hash(PasswordHasher.normalizeRecoveryCode(recovery), salt),
      creeLe: nowIso(),
    );
    await db.insert('utilisateur', user.toRow());
    settings.openSession(user.id);
    await audit(user.id, 'inscription', 'Création du compte');
    return recovery;
  }

  Future<void> verifyTwoFactor(String email, String code) async {
    final user = await _byEmail(email) ?? (throw AppError('Compte introuvable'));
    final secret = user.secretTotp ?? (throw AppError('2FA non configurée'));
    _checkNotLocked(user.id);
    if (!Totp.verify(secret, code)) {
      settings.registerFailure(user.id);
      await audit(user.id, '2fa_echec', 'Code 2FA invalide');
      throw AppError('Code invalide ou expiré');
    }
    settings.clearFailures(user.id);
    settings.openSession(user.id);
    await audit(user.id, 'connexion', 'Connexion réussie (2FA)');
  }

  Future<bool> verifyPassword(String password) async {
    final id = settings.userId;
    if (id == null) return false;
    final user = await _byId(id);
    if (user == null) return false;
    return PasswordHasher.verify(password, user.sel, user.motDePasseHash);
  }

  /// Réinitialise le mot de passe avec le code de récupération ; retourne le nouveau code.
  Future<String> resetPassword(String email, String recoveryCode, String newPassword) async {
    final user = await _byEmail(email) ?? (throw AppError('Aucun compte avec cet e-mail'));
    _checkNotLocked(user.id);
    final ok = await PasswordHasher.verify(
        PasswordHasher.normalizeRecoveryCode(recoveryCode), user.sel, user.codeRecuperationHash);
    if (!ok) {
      settings.registerFailure(user.id);
      await audit(user.id, 'reinit_echec', 'Code de récupération invalide');
      throw AppError('Code de récupération invalide');
    }
    require(newPassword.length >= K.minPasswordLength,
        'Le mot de passe doit comporter au moins ${K.minPasswordLength} caractères');
    // Nouveau sel + nouveau code de récupération (l'ancien code est consommé)
    final salt = PasswordHasher.newSalt();
    final newRecovery = PasswordHasher.newRecoveryCode();
    await db.update('utilisateur', user.id, {
      'sel': salt,
      'motDePasseHash': await PasswordHasher.hash(newPassword, salt),
      'codeRecuperationHash': await PasswordHasher.hash(PasswordHasher.normalizeRecoveryCode(newRecovery), salt),
    });
    settings.clearFailures(user.id);
    await audit(user.id, 'reinit_mdp', 'Mot de passe réinitialisé avec le code de récupération');
    return newRecovery;
  }

  Future<void> logout() async {
    final id = settings.userId;
    if (id != null) await audit(id, 'deconnexion', 'Déconnexion');
    settings.clearSession();
  }
}

// ====================================================================== Profil

class TwoFactorSetup {
  final String secret, uri;
  TwoFactorSetup(this.secret, this.uri);
}

class UserRepository extends _Repo {
  UserRepository(super.db, super.settings);

  Future<User?> current() async {
    final id = settings.userId;
    if (id == null) return null;
    final rows = await db.query('SELECT * FROM utilisateur WHERE id = ?', [id]);
    return rows.isEmpty ? null : User.fromRow(rows.first);
  }

  Stream<User?> watch() => db.watch({'utilisateur'}, current);

  Future<User> _require() async => await current() ?? (throw AppError('Profil introuvable'));

  Future<void> updateProfile(String nom, String? telephone) async {
    require(nom.trim().isNotEmpty, 'Le nom est obligatoire');
    final u = await _require();
    await db.update('utilisateur', u.id, {
      'nom': nom.trim(),
      'telephone': (telephone?.trim().isEmpty ?? true) ? null : telephone!.trim(),
    });
  }

  Future<void> updateConsent(bool localisation, bool micro) async {
    final u = await _require();
    await db.update('utilisateur', u.id, {
      'consentementLocalisation': localisation ? 1 : 0,
      'consentementMicro': micro ? 1 : 0,
    });
    await audit(u.id, 'consentements', 'Localisation=$localisation, Micro=$micro');
  }

  /// Export RGPD de toutes les données personnelles (JSON).
  Future<File> exportData() async {
    final u = await _require();
    final contacts = await db.query('SELECT * FROM contact_confiance WHERE utilisateurId = ?', [u.id]);
    final trackers = await db.query('SELECT * FROM tracker_objet WHERE utilisateurId = ?', [u.id]);
    final alerts = await db.query('SELECT * FROM alerte WHERE utilisateurId = ? ORDER BY dateDebut DESC', [u.id]);
    final alertJson = <Map<String, Object?>>[];
    for (final a in alerts) {
      final id = a['id'];
      alertJson.add({
        'id': id,
        'type': a['type'],
        'mode': a['modeDeclenchement'],
        'statut': a['statut'],
        'debut': a['dateDebut'],
        'fin': a['dateFin'],
        'positions': [
          for (final p in await db.query('SELECT * FROM position_gps WHERE alerteId = ? ORDER BY horodatage', [id]))
            {'lat': p['latitude'], 'lon': p['longitude'], 'precision': p['precision'], 'horodatage': p['horodatage']}
        ],
        'preuves': [
          for (final e in await db.query('SELECT * FROM preuve WHERE alerteId = ? ORDER BY creeLe', [id]))
            {'type': e['type'], 'sha256': e['hashIntegrite'], 'chiffree': e['estChiffree'] == 1, 'algorithme': e['algorithme'], 'cree_le': e['creeLe']}
        ],
        'notifications': [
          for (final n in await db.query('SELECT * FROM notification WHERE alerteId = ? ORDER BY envoyeeLe', [id]))
            {'contact': n['contactNom'], 'type': n['type'], 'canal': n['canal'], 'statut': n['statut'], 'date': n['envoyeeLe']}
        ],
      });
    }
    final root = {
      'export_genere_le': nowIso(),
      'utilisateur': {
        'id': u.id,
        'nom': u.nom,
        'email': u.email,
        'telephone': u.telephone,
        'deux_facteurs_actif': u.deuxFacteursActif,
        'consentement_localisation': u.consentementLocalisation,
        'consentement_micro': u.consentementMicro,
        'cree_le': u.creeLe,
      },
      'contacts': [
        for (final c in contacts)
          {
            'nom': c['nom'],
            'telephone': c['telephone'],
            'statut': c['statut'],
            'droit_alertes': c['droitAlertes'] == 1,
            'droit_position': c['droitPosition'] == 1,
            'droit_preuves': c['droitPreuves'] == 1,
          }
      ],
      'trackers': [
        for (final t in trackers)
          {
            'nom': t['nom'],
            'type_signal': t['typeSignal'],
            'statut': t['statut'],
            'arme': t['arme'] == 1,
            'latitude': t['latitude'],
            'longitude': t['longitude'],
          }
      ],
      'alertes': alertJson,
    };
    final dir = Directory('${(await getTemporaryDirectory()).path}/exports');
    await dir.create(recursive: true);
    final file = File('${dir.path}/safetrack_mes_donnees.json');
    await file.writeAsString(const JsonEncoder.withIndent('  ').convert(root));
    await audit(u.id, 'export_donnees', 'Export de mes données personnelles');
    return file;
  }

  Future<void> deleteAccount(String password) async {
    final u = await _require();
    if (!await PasswordHasher.verify(password, u.sel, u.motDePasseHash)) throw AppError('Mot de passe incorrect');
    final support = await getApplicationSupportDirectory();
    for (final a in await db.query('SELECT id FROM alerte WHERE utilisateurId = ?', [u.id])) {
      final dir = Directory('${support.path}/audio_evidence/${a['id']}');
      if (await dir.exists()) await dir.delete(recursive: true);
    }
    await db.db.delete('journal_audit', where: 'utilisateurId = ?', whereArgs: [u.id]);
    await db.delete('utilisateur', u.id); // cascade : contacts, trackers, alertes, positions, preuves, notifications
    settings.clearSession();
  }

  Future<TwoFactorSetup> prepare2FA() async {
    final u = await _require();
    final secret = Totp.newSecret();
    return TwoFactorSetup(secret, Totp.otpAuthUri(secret, u.email));
  }

  Future<void> confirm2FA(String secret, String code) async {
    final u = await _require();
    if (!Totp.verify(secret, code)) throw AppError("Code invalide. Vérifiez l'heure du téléphone et réessayez.");
    await db.update('utilisateur', u.id, {'deuxFacteursActif': 1, 'secretTotp': secret});
    await audit(u.id, '2fa_activee', 'Authentification à deux facteurs activée');
  }

  Future<void> disable2FA(String code) async {
    final u = await _require();
    final secret = u.secretTotp;
    if (secret != null && !Totp.verify(secret, code)) throw AppError('Code invalide');
    await db.update('utilisateur', u.id, {'deuxFacteursActif': 0, 'secretTotp': null});
    await audit(u.id, '2fa_desactivee', 'Authentification à deux facteurs désactivée');
  }

  Stream<List<AuditEntry>> watchAudit() => db.watch({'journal_audit'}, () async {
        final id = settings.userId;
        if (id == null) return <AuditEntry>[];
        final rows = await db.query('SELECT * FROM journal_audit WHERE utilisateurId = ? ORDER BY date DESC', [id]);
        return rows.map(AuditEntry.fromRow).toList();
      });
}

// ====================================================================== Contacts

class ContactRepository extends _Repo {
  ContactRepository(super.db, super.settings);

  String _validatePhone(String telephone) {
    final clean = cleanPhone(telephone);
    require(clean.replaceAll('+', '').length >= 6, 'Numéro de téléphone invalide');
    return clean;
  }

  Future<List<Contact>> list() async {
    final id = settings.userId;
    if (id == null) return [];
    final rows = await db.query(
        'SELECT * FROM contact_confiance WHERE utilisateurId = ? ORDER BY nom COLLATE NOCASE', [id]);
    return rows.map(Contact.fromRow).toList();
  }

  Stream<List<Contact>> watch() => db.watch({'contact_confiance'}, list);

  Future<void> add(String nom, String telephone, {required bool alertes, required bool position, required bool preuves}) async {
    require(nom.trim().isNotEmpty, 'Le nom est obligatoire');
    final c = Contact(
      id: newId(),
      utilisateurId: requireUserId(),
      nom: nom.trim(),
      telephone: _validatePhone(telephone),
      statut: 'actif',
      droitAlertes: alertes,
      droitPosition: position,
      droitPreuves: preuves,
    );
    await db.insert('contact_confiance', c.toRow());
  }

  Future<void> edit(String id, String nom, String telephone,
      {required bool alertes, required bool position, required bool preuves}) async {
    require(nom.trim().isNotEmpty, 'Le nom est obligatoire');
    await db.update('contact_confiance', id, {
      'nom': nom.trim(),
      'telephone': _validatePhone(telephone),
      'droitAlertes': alertes ? 1 : 0,
      'droitPosition': position ? 1 : 0,
      'droitPreuves': preuves ? 1 : 0,
    });
  }

  Future<void> setStatus(String id, String statut) => db.update('contact_confiance', id, {'statut': statut});

  Future<void> remove(String id) => db.delete('contact_confiance', id);
}

// ====================================================================== Trackers

class TrackerRepository extends _Repo {
  TrackerRepository(super.db, super.settings);

  Future<List<Tracker>> list() async {
    final id = settings.userId;
    if (id == null) return [];
    final rows =
        await db.query('SELECT * FROM tracker_objet WHERE utilisateurId = ? ORDER BY nom COLLATE NOCASE', [id]);
    return rows.map(Tracker.fromRow).toList();
  }

  Stream<List<Tracker>> watch() => db.watch({'tracker_objet'}, list);

  Future<Tracker?> byId(String id) async {
    final rows = await db.query('SELECT * FROM tracker_objet WHERE id = ?', [id]);
    return rows.isEmpty ? null : Tracker.fromRow(rows.first);
  }

  Future<Tracker> _require(String id) async => await byId(id) ?? (throw AppError('Tracker introuvable'));

  Future<void> add(String nom, String type) async {
    require(nom.trim().isNotEmpty, 'Le nom est obligatoire');
    await db.insert('tracker_objet', {
      'id': newId(),
      'utilisateurId': requireUserId(),
      'nom': nom.trim(),
      'typeSignal': type.isEmpty ? 'GPS' : type,
      'statut': 'actif',
      'arme': 0,
    });
  }

  Future<void> edit(String id, String nom, String type) async {
    require(nom.trim().isNotEmpty, 'Le nom est obligatoire');
    final t = await _require(id);
    final newType = type.isEmpty ? t.typeSignal : type;
    // Changer de type de signal dissocie la balise Bluetooth
    final keepBle = newType.toLowerCase() == 'bluetooth';
    await db.update('tracker_objet', id, {
      'nom': nom.trim(),
      'typeSignal': newType,
      'adresseBle': keepBle ? t.adresseBle : null,
      'arme': (!keepBle && t.adresseBle != null) ? 0 : (t.arme ? 1 : 0),
    });
  }

  Future<void> remove(String id) => db.delete('tracker_objet', id);

  Future<void> arm(String id, double lat, double lon, double rayon) async {
    final t = await _require(id);
    if (t.adresseBle != null) {
      // Balise Bluetooth : pas de zone, l'alerte part quand la balise n'est plus captée
      await db.update('tracker_objet', id,
          {'arme': 1, 'statut': 'actif', 'ancreLatitude': null, 'ancreLongitude': null, 'rayon': null});
      return;
    }
    require(rayon >= 10, "Le rayon doit être d'au moins 10 m");
    await db.update('tracker_objet', id, {
      'arme': 1,
      'statut': 'actif',
      'ancreLatitude': lat,
      'ancreLongitude': lon,
      'rayon': rayon,
      'latitude': t.latitude ?? lat,
      'longitude': t.longitude ?? lon,
      'dernierePositionLe': t.dernierePositionLe ?? nowIso(),
    });
  }

  Future<void> disarm(String id) => db.update('tracker_objet', id, {'arme': 0, 'statut': 'actif'});

  Future<void> linkBluetooth(String id, String? address) async {
    final t = await _require(id);
    await db.update('tracker_objet', id, {
      'adresseBle': address?.toUpperCase(),
      'typeSignal': address != null ? 'Bluetooth' : t.typeSignal,
      'arme': address == null ? 0 : (t.arme ? 1 : 0),
      'statut': 'actif',
    });
  }

  /// Nouvelle position de l'objet. Retourne la distance hors zone (m) si une alerte doit partir.
  Future<double?> reportPosition(String id, double lat, double lon) async {
    require(lat >= -90 && lat <= 90 && lon >= -180 && lon <= 180, 'Coordonnées invalides');
    final t = await _require(id);
    final values = <String, Object?>{'latitude': lat, 'longitude': lon, 'dernierePositionLe': nowIso()};
    double? alertDistance;
    if (t.arme && t.adresseBle == null && t.ancreLatitude != null && t.ancreLongitude != null && t.rayon != null) {
      final d = distanceMeters(t.ancreLatitude!, t.ancreLongitude!, lat, lon);
      if (d > t.rayon!) {
        // Transition dedans -> dehors : une seule alerte par sortie de zone
        if (!t.outOfZone) alertDistance = d;
        values['statut'] = 'hors_zone';
      } else {
        values['statut'] = 'actif';
      }
    }
    await db.update('tracker_objet', id, values);
    return alertDistance;
  }

  Future<void> reportBluetoothSeen(String id, double? lat, double? lon) async {
    final t = await byId(id);
    if (t == null) return;
    await db.update('tracker_objet', id, {
      'latitude': lat ?? t.latitude,
      'longitude': lon ?? t.longitude,
      'dernierePositionLe': nowIso(),
      'statut': 'actif',
    });
  }

  Future<void> markOutOfZone(String id) => db.update('tracker_objet', id, {'statut': 'hors_zone'});

  Future<List<Tracker>> bleTrackers() async {
    final id = settings.userId;
    if (id == null) return [];
    final rows =
        await db.query('SELECT * FROM tracker_objet WHERE utilisateurId = ? AND adresseBle IS NOT NULL', [id]);
    return rows.map(Tracker.fromRow).toList();
  }
}

// ====================================================================== Alertes (lecture)

class AlertRepository extends _Repo {
  AlertRepository(super.db, super.settings);

  static const _tables = {'alerte', 'position_gps', 'preuve', 'notification'};

  Future<Alert?> byId(String id) async {
    final rows = await db.query('SELECT * FROM alerte WHERE id = ?', [id]);
    return rows.isEmpty ? null : Alert.fromRow(rows.first);
  }

  Future<Alert?> active() async {
    final id = settings.userId;
    if (id == null) return null;
    final rows = await db.query(
        "SELECT * FROM alerte WHERE utilisateurId = ? AND statut = 'active' ORDER BY dateDebut DESC LIMIT 1", [id]);
    return rows.isEmpty ? null : Alert.fromRow(rows.first);
  }

  /// Toute alerte active, quel que soit le compte (reprise après redémarrage).
  Future<Alert?> anyActive() async {
    final rows = await db.query("SELECT * FROM alerte WHERE statut = 'active' ORDER BY dateDebut DESC LIMIT 1");
    return rows.isEmpty ? null : Alert.fromRow(rows.first);
  }

  Stream<Alert?> watchActive() => db.watch({'alerte'}, active);

  Future<List<Alert>> list() async {
    final id = settings.userId;
    if (id == null) return [];
    final rows = await db.query('SELECT * FROM alerte WHERE utilisateurId = ? ORDER BY dateDebut DESC', [id]);
    return rows.map(Alert.fromRow).toList();
  }

  Stream<List<Alert>> watchAll() => db.watch({'alerte'}, list);

  Future<List<GpsPosition>> positions(String alertId) async =>
      (await db.query('SELECT * FROM position_gps WHERE alerteId = ? ORDER BY horodatage ASC', [alertId]))
          .map(GpsPosition.fromRow)
          .toList();

  Future<List<Evidence>> evidence(String alertId) async =>
      (await db.query('SELECT * FROM preuve WHERE alerteId = ? ORDER BY creeLe ASC', [alertId]))
          .map(Evidence.fromRow)
          .toList();

  Future<List<AlertNotification>> notifications(String alertId) async =>
      (await db.query('SELECT * FROM notification WHERE alerteId = ? ORDER BY envoyeeLe ASC', [alertId]))
          .map(AlertNotification.fromRow)
          .toList();

  Future<AlertDetail?> detail(String alertId) async {
    final a = await byId(alertId);
    if (a == null) return null;
    return AlertDetail(a, await positions(alertId), await evidence(alertId), await notifications(alertId));
  }

  Stream<AlertDetail?> watchDetail(String alertId) => db.watch(_tables, () => detail(alertId));

  /// Positions de l'alerte active (trajet sur la carte).
  Stream<List<GpsPosition>> watchActiveTrail() => db.watch({'alerte', 'position_gps'}, () async {
        final a = await active();
        return a == null ? <GpsPosition>[] : positions(a.id);
      });
}
