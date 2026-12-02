import 'dart:async';

import 'package:flutter/foundation.dart';

import '../core/constants.dart';
import '../core/format.dart';
import '../data/repositories.dart';
import '../data/settings.dart';
import '../platform/native_bridge.dart';
import 'alert_engine.dart';
import 'local_notifications.dart';
import 'sound_effects.dart';

class PendingTrigger {
  final String type;
  final int secondsRemaining, total;
  PendingTrigger(this.type, this.secondsRemaining, this.total);
}

/// Point d'entrée unique du déclenchement (bouton SOS, secousse, chute, notification).
/// Un décompte annulable précède toujours l'envoi pour éviter les fausses alertes ;
/// il fonctionne aussi écran éteint (vibration + notification avec « Annuler »).
class EmergencyTrigger extends ChangeNotifier {
  EmergencyTrigger(this._engine, this._alerts, this._settings, this._native, this._sounds, this._notifications) {
    _engine.onAutomaticTrigger = request;
    _native.notificationActions.listen((action) {
      if (action == 'sos') request(K.typeManuel);
      if (action == 'cancel_countdown') cancel();
    });
  }

  final AlertEngine _engine;
  final AlertRepository _alerts;
  final Settings _settings;
  final NativeBridge _native;
  final SoundEffects _sounds;
  final LocalNotifications _notifications;

  PendingTrigger? _pending;
  PendingTrigger? get pending => _pending;

  bool _starting = false;
  bool get isStarting => _starting;

  int _generation = 0;
  bool get _running => _pending != null || _starting;

  final _started = StreamController<String>.broadcast();
  final _errors = StreamController<String>.broadcast();

  /// Identifiant de l'alerte qui vient de démarrer (navigation vers l'écran d'alerte).
  Stream<String> get started => _started.stream;
  Stream<String> get errors => _errors.stream;

  /// Lance le décompte. Ignoré si un décompte ou une alerte est déjà en cours.
  Future<void> request(String type) async {
    if (!_settings.isLoggedIn || _running) return;
    if (await _alerts.active() != null) return;
    final gen = ++_generation;
    final total = type == K.typeManuel ? K.sosCountdownSeconds : K.autoCountdownSeconds;
    for (var remaining = total; remaining >= 1; remaining--) {
      if (gen != _generation) return;
      _pending = PendingTrigger(type, remaining, total);
      notifyListeners();
      _native.vibrate(remaining <= 3 ? 250 : 120);
      _sounds.countdownTick(remaining);
      _notifications.countdown(
          'Alerte dans $remaining s (${alertTypeLabel(type)})', "Touchez « Annuler » s'il s'agit d'une fausse alerte.");
      await Future<void>.delayed(const Duration(seconds: 1));
    }
    if (gen != _generation) return;
    _pending = null;
    _starting = true;
    notifyListeners();
    await _notifications.clearCountdown();
    try {
      final alert = await _engine.startAlert(type);
      _sounds.alertStarted();
      _native.vibrate(600);
      _started.add(alert.id);
    } catch (e) {
      _sounds.cancelled();
      _errors.add(e is AppError ? e.message : 'Erreur de déclenchement');
    } finally {
      _starting = false;
      notifyListeners();
    }
  }

  void cancel() {
    if (_pending == null) return;
    _generation++;
    _pending = null;
    _sounds.cancelled();
    _notifications.clearCountdown();
    notifyListeners();
  }
}
