import 'dart:async';
import 'dart:io';

import 'package:flutter/widgets.dart';
import 'package:geolocator/geolocator.dart';
import 'package:path_provider/path_provider.dart';
import 'package:permission_handler/permission_handler.dart';
import 'package:record/record.dart';

import '../core/constants.dart';
import '../core/format.dart';
import '../data/database.dart';
import '../data/models.dart';
import '../data/repositories.dart';
import '../data/settings.dart';
import '../platform/native_bridge.dart';
import '../security/evidence_crypto.dart';
import 'alert_notifier.dart';
import 'ble_service.dart';
import 'local_notifications.dart';
import 'location_service.dart';
import 'motion_monitor.dart';

/// Cœur de SafeTrack, entièrement sur le téléphone (aucun serveur).
///
/// Mode « alerte » :
///  1. positions GPS continues, enregistrées (historique) ;
///  2. SMS immédiat aux contacts avec le lien de localisation, puis mises à jour régulières ;
///  3. enregistrement audio par segments de 30 s, chiffrés (AES-256-GCM) et horodatés (SHA-256).
///
/// Mode « protection » (facultatif) : secousse, chute et balises Bluetooth surveillées écran éteint.
///
/// Sur Android, un service de premier plan garde le processus actif ; il doit être démarré pendant
/// que l'application est visible (règle Android 14) : c'est pourquoi la protection le garde prêt.
class AlertEngine extends ChangeNotifier with WidgetsBindingObserver {
  AlertEngine({
    required this.db,
    required this.settings,
    required this.alerts,
    required this.trackers,
    required this.notifier,
    required this.native,
    required this.location,
    required this.crypto,
    required this.notifications,
    required BleScanner bleScanner,
  }) {
    _motion = MotionMonitor(
      onShake: () => onAutomaticTrigger?.call(K.typeSecousse),
      onFall: () => onAutomaticTrigger?.call(K.typeChute),
    );
    _ble = BleTrackerMonitor(bleScanner, trackers, location, (t) => trackerLost(t));
  }

  final AppDatabase db;
  final Settings settings;
  final AlertRepository alerts;
  final TrackerRepository trackers;
  final AlertNotifier notifier;
  final NativeBridge native;
  final LocationService location;
  final EvidenceCrypto crypto;
  final LocalNotifications notifications;

  /// Branché sur le déclencheur (décompte annulable) : secousse ou chute détectée.
  void Function(String type)? onAutomaticTrigger;

  late final MotionMonitor _motion;
  late final BleTrackerMonitor _ble;
  final _recorder = AudioRecorder();

  bool _appVisible = false;
  bool get appVisible => _appVisible;

  String? _alertId;
  String? get runningAlertId => _alertId;

  bool _guarding = false;
  bool get guarding => _guarding;

  int _contactsNotified = 0;
  bool _startSmsSent = false;
  DateTime _lastSms = DateTime.fromMillisecondsSinceEpoch(0);
  Position? _lastSmsPos;
  StreamSubscription<Position>? _locSub;
  Timer? _firstFixTimer;
  Completer<void>? _segmentWait;
  Future<void>? _audioLoop;
  bool _syncing = false, _syncAgain = false;

  // ------------------------------------------------------------------ Cycle de vie

  void init() {
    WidgetsBinding.instance.addObserver(this);
    final state = WidgetsBinding.instance.lifecycleState;
    _appVisible = state == AppLifecycleState.resumed;
    settings.addListener(_onSettingsChanged);
    sync();
  }

  bool _lastGuardSetting = false, _lastLoggedIn = false, _lastShake = true, _lastFall = true;

  void _onSettingsChanged() {
    final changed = settings.guardEnabled != _lastGuardSetting ||
        settings.isLoggedIn != _lastLoggedIn ||
        settings.shakeEnabled != _lastShake ||
        settings.fallEnabled != _lastFall;
    if (changed) sync();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    final visible = state == AppLifecycleState.resumed;
    if (visible == _appVisible) return;
    _appVisible = visible;
    sync();
  }

  /// Aligne l'état (service, capteurs, alerte) sur la base et les préférences.
  Future<void> sync() async {
    if (_syncing) {
      _syncAgain = true;
      return;
    }
    _syncing = true;
    try {
      do {
        _syncAgain = false;
        await _syncOnce();
      } while (_syncAgain);
    } finally {
      _syncing = false;
    }
  }

  Future<void> _syncOnce() async {
    _lastGuardSetting = settings.guardEnabled;
    _lastLoggedIn = settings.isLoggedIn;
    _lastShake = settings.shakeEnabled;
    _lastFall = settings.fallEnabled;

    final loggedIn = settings.isLoggedIn;
    final active = loggedIn ? await alerts.active() : null;
    final serviceRunning = await native.isServiceRunning();

    if (active != null) {
      if (_alertId != active.id) {
        // Reprise d'une alerte (application relancée, téléphone redémarré…)
        if (_appVisible || serviceRunning || Platform.isIOS) {
          await _startService('alert');
          await _enterAlert(active);
        }
      }
    } else if (_alertId != null) {
      await _leaveAlert(finalizeAudio: true);
    }

    if (_alertId == null) {
      final wantGuard = loggedIn && settings.guardEnabled;
      if (wantGuard && (_appVisible || serviceRunning)) {
        if (await _startService('guard')) {
          _guarding = true;
          if (Platform.isAndroid) _ble.start();
        }
      } else if (!wantGuard && _guarding) {
        _guarding = false;
        _ble.stop();
        await native.stopService();
      }
      // Capteurs : application ouverte, ou protection active écran éteint
      final motionWanted = loggedIn && (_appVisible || (_guarding && Platform.isAndroid));
      if (motionWanted) {
        _motion.stop();
        _motion.start(shake: settings.shakeEnabled, fall: settings.fallEnabled);
      } else {
        _motion.stop();
      }
    } else {
      _motion.stop();
    }
    await native.setFlags(guard: loggedIn && settings.guardEnabled, alert: _alertId != null);
    notifyListeners();
  }

  // ------------------------------------------------------------------ Service Android

  Future<bool> _startService(String mode) async {
    if (!Platform.isAndroid) return true;
    if (!await _hasLocationPermission() && !await Permission.microphone.isGranted) return false;
    final (title, text) = _serviceTexts(mode);
    return native.startService(mode: mode, title: title, text: text);
  }

  (String, String) _serviceTexts(String mode) {
    if (mode == 'alert') {
      return (
        'Alerte SafeTrack en cours',
        _contactsNotified > 0
            ? '$_contactsNotified contact(s) prévenu(s) par SMS • position et audio enregistrés'
            : 'Position partagée et audio enregistré comme preuve'
      );
    }
    final watched = [
      if (settings.shakeEnabled) 'secousse',
      if (settings.fallEnabled) 'chute',
      'objets Bluetooth',
    ].join(', ');
    return ('Protection SafeTrack active', 'Surveillance : $watched');
  }

  void _refreshServiceNotification() {
    if (!Platform.isAndroid) return;
    final mode = _alertId != null ? 'alert' : 'guard';
    final (title, text) = _serviceTexts(mode);
    native.updateService(mode: mode, title: title, text: text);
  }

  Future<bool> _hasLocationPermission() => location.hasPermission();

  // ------------------------------------------------------------------ Alerte

  /// Crée l'alerte et lance GPS, SMS et audio.
  Future<Alert> startAlert(String type) async {
    final userId = settings.userId ?? (throw AppError('Session expirée, reconnectez-vous'));
    final existing = await alerts.active();
    if (existing != null) {
      if (_alertId != existing.id) {
        await _startService('alert');
        await _enterAlert(existing);
      }
      return existing;
    }
    final alert = Alert(
      id: newId(),
      utilisateurId: userId,
      type: type,
      modeDeclenchement: type == K.typeManuel ? 'manuel' : 'automatique',
      statut: 'active',
      dateDebut: nowIso(),
    );
    await db.insert('alerte', alert.toRow());

    final serviceOk = await _startService('alert');
    if (serviceOk) {
      await _enterAlert(alert);
    } else {
      // Service indisponible (aucune permission GPS/micro, ou démarrage refusé en arrière-plan) :
      // on prévient quand même les contacts par SMS, avec la dernière position connue si possible.
      _alertId = alert.id;
      unawaited(() async {
        final pos = await location.current(timeout: const Duration(seconds: 8));
        if (pos != null) {
          await db.update('alerte', alert.id, {'latitude': pos.latitude, 'longitude': pos.longitude});
          await _insertPosition(alert.id, pos);
        }
        _startSmsSent = true;
        _contactsNotified = await notifier.notifyStart(alert, pos?.latitude, pos?.longitude, pos?.accuracy);
        notifyListeners();
      }());
    }
    await native.setFlags(guard: settings.guardEnabled, alert: true);
    notifyListeners();
    return alert;
  }

  Future<void> _enterAlert(Alert alert) async {
    if (_alertId == alert.id && (_locSub != null || _audioLoop != null)) return;
    _alertId = alert.id;
    _motion.stop();
    _contactsNotified = 0;
    _lastSms = DateTime.fromMillisecondsSinceEpoch(0);
    _lastSmsPos = null;
    final previous = await alerts.notifications(alert.id);
    _startSmsSent = previous.any((n) => n.type == 'debut');
    _contactsNotified = previous.where((n) => n.type == 'debut' && n.statut != 'echouee').length;
    if (_alertId != alert.id) return;
    await _startTracking(alert);
    _audioLoop = _runAudioLoop(alert.id);
    _refreshServiceNotification();
    notifyListeners();
  }

  Future<void> _startTracking(Alert alert) async {
    await _locSub?.cancel();
    _firstFixTimer?.cancel();
    if (!await _hasLocationPermission()) {
      _sendStartOnce(alert, null);
      return;
    }
    // Si aucune position n'arrive rapidement (intérieur, GPS lent), on prévient quand même les contacts.
    _firstFixTimer = Timer(K.firstFixTimeout, () => _sendStartOnce(alert, null));
    _locSub = location.stream(background: true).listen(
          (pos) => _onLocation(alert, pos),
          onError: (_) {},
          cancelOnError: false,
        );
  }

  Future<void> _insertPosition(String alertId, Position pos) => db.insert('position_gps', {
        'id': newId(),
        'alerteId': alertId,
        'latitude': pos.latitude,
        'longitude': pos.longitude,
        'precision': pos.accuracy,
        'horodatage': pos.timestamp.toUtc().toIso8601String(),
      });

  Future<void> _onLocation(Alert alert, Position pos) async {
    if (_alertId != alert.id) return;
    try {
      await _insertPosition(alert.id, pos);
      final current = await alerts.byId(alert.id);
      if (current == null || !current.isActive) return;
      if (current.latitude == null) {
        await db.update('alerte', alert.id, {'latitude': pos.latitude, 'longitude': pos.longitude});
      }
      if (!_startSmsSent) {
        _firstFixTimer?.cancel();
        _sendStartOnce(current, pos);
        return;
      }
      // Mises à jour régulières de la position par SMS
      final now = DateTime.now();
      if (now.difference(_lastSms) < Duration(minutes: settings.smsIntervalMinutes)) return;
      final last = _lastSmsPos;
      final moved = last == null ||
          distanceMeters(last.latitude, last.longitude, pos.latitude, pos.longitude) >= K.smsMinMoveMeters;
      final forced = now.difference(_lastSms) >= const Duration(minutes: K.smsForceUpdateMinutes);
      if (moved || forced) {
        _lastSms = now;
        _lastSmsPos = pos;
        await notifier.notifyPosition(current, pos.latitude, pos.longitude, pos.accuracy);
      }
    } catch (_) {
      // Une position perdue ne doit jamais interrompre l'alerte
    }
  }

  void _sendStartOnce(Alert alert, Position? pos) {
    if (_startSmsSent) return;
    _startSmsSent = true;
    _lastSms = DateTime.now();
    _lastSmsPos = pos;
    unawaited(() async {
      _contactsNotified = await notifier.notifyStart(alert, pos?.latitude, pos?.longitude, pos?.accuracy);
      _refreshServiceNotification();
      notifyListeners();
    }());
  }

  // ------------------------------------------------------------------ Audio

  Future<String> _audioDir(String alertId) async {
    final dir = Directory('${(await getApplicationSupportDirectory()).path}/audio_evidence/$alertId');
    await dir.create(recursive: true);
    return dir.path;
  }

  Future<void> _runAudioLoop(String alertId) async {
    if (!await Permission.microphone.isGranted) return;
    while (_alertId == alertId) {
      // Stockage presque plein : on suspend l'enregistrement plutôt que de planter
      final free = await native.freeBytes();
      if (free != null && free < K.minFreeSpaceBytes) {
        await _wait(const Duration(seconds: 5));
        continue;
      }
      final stamp = DateTime.now().toIso8601String().replaceAll(RegExp(r'[^0-9]'), '').substring(0, 14);
      final path = '${await _audioDir(alertId)}/AUD_$stamp.m4a';
      try {
        await _recorder.start(
          const RecordConfig(encoder: AudioEncoder.aacLc, bitRate: 64000, sampleRate: 44100, numChannels: 1),
          path: path,
        );
      } catch (_) {
        await _wait(const Duration(seconds: 5));
        continue;
      }
      await _wait(K.audioSegment);
      await _finishSegment(alertId);
    }
  }

  Future<void> _wait(Duration d) {
    final c = Completer<void>();
    _segmentWait = c;
    final t = Timer(d, () {
      if (!c.isCompleted) c.complete();
    });
    return c.future.whenComplete(t.cancel);
  }

  Future<void> _finishSegment(String alertId) async {
    String? path;
    try {
      if (await _recorder.isRecording()) path = await _recorder.stop();
    } catch (_) {}
    if (path == null) return;
    final file = File(path);
    if (!await file.exists() || await file.length() == 0) return;
    try {
      final r = await crypto.encryptAndReplace(file);
      await db.insert('preuve', {
        'id': newId(),
        'alerteId': alertId,
        'type': 'audio',
        'cheminFichier': r.encryptedFile.path,
        'taille': r.originalSize,
        'hashIntegrite': r.sha256,
        'estChiffree': 1,
        'algorithme': EvidenceCrypto.algorithm,
        'longueurCle': EvidenceCrypto.keyLength,
        'vecteurInit': r.ivBase16,
        'creeLe': nowIso(),
      });
    } catch (_) {}
  }

  // ------------------------------------------------------------------ Fin d'alerte

  Future<void> endAlert(String alertId) async {
    final alert = await alerts.byId(alertId) ?? (throw AppError('Alerte introuvable'));
    final endedAt = nowIso();
    await db.update('alerte', alertId, {'statut': 'terminee', 'dateFin': endedAt});
    if (_alertId == alertId) await _leaveAlert(finalizeAudio: true);
    final positions = await alerts.positions(alertId);
    final evidence = await alerts.evidence(alertId);
    final last = positions.isEmpty ? null : positions.last;
    unawaited(notifier.notifyEnd(
      Alert(
        id: alert.id,
        utilisateurId: alert.utilisateurId,
        type: alert.type,
        modeDeclenchement: alert.modeDeclenchement,
        statut: 'terminee',
        dateDebut: alert.dateDebut,
        dateFin: endedAt,
      ),
      evidence.length,
      last?.latitude ?? alert.latitude,
      last?.longitude ?? alert.longitude,
    ));
    await sync();
  }

  Future<void> _leaveAlert({required bool finalizeAudio}) async {
    final ending = _alertId;
    _alertId = null;
    _firstFixTimer?.cancel();
    await _locSub?.cancel();
    _locSub = null;
    final w = _segmentWait;
    if (w != null && !w.isCompleted) w.complete();
    final loop = _audioLoop;
    _audioLoop = null;
    if (loop != null) {
      try {
        await loop.timeout(const Duration(seconds: 10));
      } catch (_) {}
    }
    // Finalise le segment en cours (il devient une preuve)
    if (finalizeAudio && ending != null) await _finishSegment(ending);
    if (!(settings.guardEnabled && settings.isLoggedIn)) {
      await native.stopService();
    }
    notifyListeners();
  }

  int get contactsNotified => _contactsNotified;

  // ------------------------------------------------------------------ Objets suivis

  /// Enregistre un « déplacement suspect » (historique) et avertit l'utilisateur.
  Future<void> trackerAlert(Tracker t, double? lat, double? lon, String message) async {
    final now = nowIso();
    final alertId = newId();
    await db.insert('alerte', {
      'id': alertId,
      'utilisateurId': t.utilisateurId,
      'type': K.typeDeplacement,
      'modeDeclenchement': 'automatique',
      'statut': 'terminee',
      'latitude': lat,
      'longitude': lon,
      'dateDebut': now,
      'dateFin': now,
      'trackerId': t.id,
    });
    if (lat != null && lon != null) {
      await db.insert('position_gps',
          {'id': newId(), 'alerteId': alertId, 'latitude': lat, 'longitude': lon, 'precision': null, 'horodatage': now});
    }
    await notifier.recordLocal(alertId, 'tracker', 'Vous (notification « ${t.nom} »)');
    await notifications.trackerAlert('Déplacement suspect : ${t.nom}', message);
  }

  /// Balise Bluetooth armée qui n'est plus captée.
  Future<bool> trackerLost(Tracker t) async {
    final fresh = await trackers.byId(t.id);
    if (fresh == null || !fresh.arme || fresh.outOfZone) return false;
    await trackers.markOutOfZone(t.id);
    await trackerAlert(fresh, fresh.latitude, fresh.longitude,
        "Le détecteur Bluetooth n'est plus capté : l'objet s'est éloigné du téléphone.");
    return true;
  }

  /// Nouvelle position d'un objet GPS ; alerte s'il sort de sa zone. Retourne true si alerte.
  Future<bool> reportTrackerPosition(Tracker t, double lat, double lon) async {
    final distance = await trackers.reportPosition(t.id, lat, lon);
    if (distance == null) return false;
    await trackerAlert(t, lat, lon,
        "L'objet est à ${distance.round()} m de son point d'ancrage (zone autorisée : ${t.rayon?.round()} m).");
    return true;
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    settings.removeListener(_onSettingsChanged);
    _motion.stop();
    _ble.stop();
    _recorder.dispose();
    super.dispose();
  }
}
