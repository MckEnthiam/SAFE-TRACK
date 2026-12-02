import 'dart:async';
import 'dart:io';

import 'package:flutter/services.dart';

/// Passerelle vers le code natif (Kotlin sur Android, Swift sur iOS) :
/// envoi des SMS, service de premier plan, notifications avec actions, vibration, réglages.
class NativeBridge {
  NativeBridge() {
    _channel.setMethodCallHandler(_onCall);
  }

  static const _channel = MethodChannel('safetrack/native');

  final _smsStatus = StreamController<({String id, bool ok})>.broadcast();
  final _actions = StreamController<String>.broadcast();

  /// Résultat réel d'envoi des SMS (Android : accepté ou refusé par le réseau).
  Stream<({String id, bool ok})> get smsStatus => _smsStatus.stream;

  /// Actions touchées dans une notification : `sos`, `cancel_countdown`.
  Stream<String> get notificationActions => _actions.stream;

  Future<Object?> _onCall(MethodCall call) async {
    switch (call.method) {
      case 'smsStatus':
        final args = Map<String, Object?>.from(call.arguments as Map);
        _smsStatus.add((id: args['id'] as String, ok: args['ok'] == true));
        return null;
      case 'notificationAction':
        _actions.add(call.arguments as String);
        return null;
    }
    return null;
  }

  Future<T?> _invoke<T>(String method, [Object? args]) async {
    try {
      return await _channel.invokeMethod<T>(method, args);
    } on PlatformException {
      return null;
    } on MissingPluginException {
      return null;
    }
  }

  /// Signale que Dart est prêt : les événements reçus pendant le démarrage sont rejoués.
  Future<void> ready() async {
    final r = await _invoke<Map<Object?, Object?>>('ready');
    if (r == null) return;
    for (final s in (r['sms'] as List?) ?? const []) {
      final m = Map<String, Object?>.from(s as Map);
      _smsStatus.add((id: m['id'] as String, ok: m['ok'] == true));
    }
    for (final a in (r['actions'] as List?) ?? const []) {
      _actions.add(a as String);
    }
  }

  /// Mémorise l'état pour la notification de reprise après redémarrage du téléphone.
  Future<void> setFlags({required bool guard, required bool alert}) =>
      _invoke<void>('setFlags', {'guard': guard, 'alert': alert});

  // ------------------------------------------------------------------ SMS

  /// Envoi direct par le réseau GSM (Android uniquement). Retourne true si le SMS a été remis au système.
  Future<bool> sendSms(String number, String message, {String? trackingId}) async =>
      await _invoke<bool>('sendSms', {'number': number, 'message': message, 'id': trackingId}) ?? false;

  /// Explique pourquoi l'envoi est impossible (mode avion, pas de SIM…), ou null si tout est prêt.
  Future<String?> smsUnavailableReason() => _invoke<String>('smsUnavailableReason');

  /// iOS : ouvre Messages pré-rempli (Apple interdit l'envoi automatique).
  /// Retourne `sent`, `cancelled`, `failed` ou `unavailable`.
  Future<String> composeSms(List<String> recipients, String body) async =>
      await _invoke<String>('composeSms', {'recipients': recipients, 'body': body}) ?? 'unavailable';

  // ------------------------------------------------------------------ Service de premier plan (Android)

  /// Démarre (ou met à jour) le service. [mode] : `guard` ou `alert`.
  /// Doit être appelé pendant que l'application est visible (règle Android 14).
  Future<bool> startService({required String mode, required String title, required String text}) async {
    if (!Platform.isAndroid) return true;
    return await _invoke<bool>('startService', {'mode': mode, 'title': title, 'text': text}) ?? false;
  }

  Future<void> updateService({required String mode, required String title, required String text}) async {
    if (!Platform.isAndroid) return;
    await _invoke<void>('updateService', {'mode': mode, 'title': title, 'text': text});
  }

  Future<void> stopService() async {
    if (!Platform.isAndroid) return;
    await _invoke<void>('stopService');
  }

  Future<bool> isServiceRunning() async => await _invoke<bool>('isServiceRunning') ?? false;

  // ------------------------------------------------------------------ Notifications natives (Android)

  Future<void> showCountdown(String title, String text) => _invoke<void>('showCountdown', {'title': title, 'text': text});
  Future<void> clearCountdown() => _invoke<void>('clearCountdown');

  Future<void> showTrackerAlert(String title, String text) =>
      _invoke<void>('showTrackerAlert', {'title': title, 'text': text});

  // ------------------------------------------------------------------ Divers

  Future<void> vibrate(int ms) => _invoke<void>('vibrate', {'ms': ms});

  Future<void> openBatterySettings() => _invoke<void>('openBatterySettings');

  /// Joue un son court via le canal « notifications » (respecte le mode silencieux).
  Future<void> playTone(String tone) => _invoke<void>('playTone', {'tone': tone});

  Future<String> appVersion() async => await _invoke<String>('appVersion') ?? '';

  /// Espace libre sur le stockage interne (null si inconnu).
  Future<int?> freeBytes() => _invoke<int>('freeBytes');
}
