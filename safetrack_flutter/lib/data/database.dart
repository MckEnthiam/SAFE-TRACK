import 'dart:async';
import 'dart:io';

import 'package:path_provider/path_provider.dart';
import 'package:sqflite_sqlcipher/sqflite.dart';

import '../core/constants.dart';

/// Base locale chiffrée (SQLCipher, AES-256). Aucune donnée ne quitte le téléphone.
///
/// [changes] signale les tables modifiées : les écrans se mettent à jour automatiquement.
class AppDatabase {
  AppDatabase._(this.db);

  final Database db;
  final _changes = StreamController<Set<String>>.broadcast();

  static const _version = 1;

  static Future<AppDatabase> open(String passphrase) async {
    final dir = await getApplicationSupportDirectory();
    final path = '${dir.path}${Platform.pathSeparator}${K.databaseName}';
    Database db;
    try {
      db = await _open(path, passphrase);
    } on DatabaseException {
      // Base illisible (clé perdue après une restauration du téléphone…) :
      // elle est mise de côté, jamais supprimée, puis une base neuve est créée.
      final f = File(path);
      if (await f.exists()) {
        await f.rename('$path.illisible-${DateTime.now().millisecondsSinceEpoch}');
      }
      db = await _open(path, passphrase);
    }
    return AppDatabase._(db);
  }

  static Future<Database> _open(String path, String passphrase) => openDatabase(
        path,
        password: passphrase,
        version: _version,
        onConfigure: (db) async => db.execute('PRAGMA foreign_keys = ON'),
        onCreate: (db, _) async {
          final batch = db.batch();
          for (final sql in _schema) {
            batch.execute(sql);
          }
          await batch.commit(noResult: true);
        },
      );

  static const _schema = [
    '''CREATE TABLE utilisateur (
      id TEXT PRIMARY KEY, nom TEXT NOT NULL, email TEXT NOT NULL UNIQUE, telephone TEXT,
      motDePasseHash TEXT NOT NULL, sel TEXT NOT NULL, deuxFacteursActif INTEGER NOT NULL DEFAULT 0,
      secretTotp TEXT, codeRecuperationHash TEXT NOT NULL,
      consentementLocalisation INTEGER NOT NULL DEFAULT 0, consentementMicro INTEGER NOT NULL DEFAULT 0,
      creeLe TEXT NOT NULL)''',
    '''CREATE TABLE contact_confiance (
      id TEXT PRIMARY KEY, utilisateurId TEXT NOT NULL REFERENCES utilisateur(id) ON DELETE CASCADE,
      nom TEXT NOT NULL, telephone TEXT NOT NULL, statut TEXT NOT NULL,
      droitAlertes INTEGER NOT NULL, droitPosition INTEGER NOT NULL, droitPreuves INTEGER NOT NULL)''',
    'CREATE INDEX idx_contact_user ON contact_confiance(utilisateurId)',
    '''CREATE TABLE tracker_objet (
      id TEXT PRIMARY KEY, utilisateurId TEXT NOT NULL REFERENCES utilisateur(id) ON DELETE CASCADE,
      nom TEXT NOT NULL, typeSignal TEXT NOT NULL, statut TEXT NOT NULL, arme INTEGER NOT NULL DEFAULT 0,
      ancreLatitude REAL, ancreLongitude REAL, rayon REAL, latitude REAL, longitude REAL,
      dernierePositionLe TEXT, adresseBle TEXT)''',
    'CREATE INDEX idx_tracker_user ON tracker_objet(utilisateurId)',
    '''CREATE TABLE alerte (
      id TEXT PRIMARY KEY, utilisateurId TEXT NOT NULL REFERENCES utilisateur(id) ON DELETE CASCADE,
      type TEXT NOT NULL, modeDeclenchement TEXT NOT NULL, statut TEXT NOT NULL,
      latitude REAL, longitude REAL, dateDebut TEXT NOT NULL, dateFin TEXT, trackerId TEXT)''',
    'CREATE INDEX idx_alerte_user ON alerte(utilisateurId)',
    '''CREATE TABLE position_gps (
      id TEXT PRIMARY KEY, alerteId TEXT NOT NULL REFERENCES alerte(id) ON DELETE CASCADE,
      latitude REAL NOT NULL, longitude REAL NOT NULL, precision REAL, horodatage TEXT NOT NULL)''',
    'CREATE INDEX idx_position_alerte ON position_gps(alerteId)',
    '''CREATE TABLE preuve (
      id TEXT PRIMARY KEY, alerteId TEXT NOT NULL REFERENCES alerte(id) ON DELETE CASCADE,
      type TEXT NOT NULL, cheminFichier TEXT NOT NULL, taille INTEGER NOT NULL, hashIntegrite TEXT NOT NULL,
      estChiffree INTEGER NOT NULL, algorithme TEXT NOT NULL, longueurCle INTEGER NOT NULL,
      vecteurInit TEXT NOT NULL, creeLe TEXT NOT NULL)''',
    'CREATE INDEX idx_preuve_alerte ON preuve(alerteId)',
    '''CREATE TABLE notification (
      id TEXT PRIMARY KEY, alerteId TEXT NOT NULL REFERENCES alerte(id) ON DELETE CASCADE,
      contactId TEXT, contactNom TEXT NOT NULL, type TEXT NOT NULL, canal TEXT NOT NULL,
      statut TEXT NOT NULL, envoyeeLe TEXT NOT NULL)''',
    'CREATE INDEX idx_notification_alerte ON notification(alerteId)',
    '''CREATE TABLE journal_audit (
      id TEXT PRIMARY KEY, utilisateurId TEXT NOT NULL, action TEXT NOT NULL,
      details TEXT NOT NULL, date TEXT NOT NULL)''',
    'CREATE INDEX idx_audit_user ON journal_audit(utilisateurId)',
  ];

  // ------------------------------------------------------------------ Écriture

  Future<void> insert(String table, Map<String, Object?> row) async {
    await db.insert(table, row);
    notify({table});
  }

  /// Met à jour la ligne en place (jamais de REPLACE : il effacerait en cascade les données liées).
  Future<void> update(String table, String id, Map<String, Object?> values) async {
    await db.update(table, values, where: 'id = ?', whereArgs: [id]);
    notify({table});
  }

  Future<void> delete(String table, String id) async {
    await db.delete(table, where: 'id = ?', whereArgs: [id]);
    notify(_cascade(table));
  }

  Set<String> _cascade(String table) {
    switch (table) {
      case 'utilisateur':
        return {'utilisateur', 'contact_confiance', 'tracker_objet', 'alerte', 'position_gps', 'preuve', 'notification'};
      case 'alerte':
        return {'alerte', 'position_gps', 'preuve', 'notification'};
      default:
        return {table};
    }
  }

  void notify(Set<String> tables) {
    if (!_changes.isClosed) _changes.add(tables);
  }

  // ------------------------------------------------------------------ Lecture

  Future<List<Map<String, Object?>>> query(String sql, [List<Object?> args = const []]) => db.rawQuery(sql, args);

  /// Flux qui renvoie le résultat de [load] puis à nouveau à chaque modification de [tables].
  Stream<T> watch<T>(Set<String> tables, Future<T> Function() load) {
    late StreamController<T> controller;
    StreamSubscription<Set<String>>? sub;
    var running = false, pending = false;

    Future<void> refresh() async {
      if (running) {
        pending = true;
        return;
      }
      running = true;
      try {
        do {
          pending = false;
          final value = await load();
          if (!controller.isClosed) controller.add(value);
        } while (pending && !controller.isClosed);
      } catch (e, s) {
        if (!controller.isClosed) controller.addError(e, s);
      } finally {
        running = false;
      }
    }

    controller = StreamController<T>(
      onListen: () {
        sub = _changes.stream.listen((changed) {
          if (changed.any(tables.contains)) refresh();
        });
        refresh();
      },
      onCancel: () => sub?.cancel(),
    );
    return controller.stream;
  }
}
