import 'dart:io';

import 'package:flutter_local_notifications/flutter_local_notifications.dart';

import '../platform/native_bridge.dart';

/// Notifications simples. Android : notifications natives (avec boutons SOS / Annuler).
/// iOS : notifications locales via flutter_local_notifications.
class LocalNotifications {
  LocalNotifications(this._native);

  final NativeBridge _native;
  final _plugin = FlutterLocalNotificationsPlugin();
  bool _ready = false;
  int _nextId = 100;

  Future<void> init() async {
    if (!Platform.isIOS) return;
    try {
      await _plugin.initialize(
        settings: const InitializationSettings(
          iOS: DarwinInitializationSettings(
            requestAlertPermission: false,
            requestBadgePermission: false,
            requestSoundPermission: false,
          ),
        ),
      );
      _ready = true;
    } catch (_) {}
  }

  Future<void> requestPermission() async {
    if (!Platform.isIOS || !_ready) return;
    await _plugin
        .resolvePlatformSpecificImplementation<IOSFlutterLocalNotificationsPlugin>()
        ?.requestPermissions(alert: true, sound: true, badge: false);
  }

  Future<void> trackerAlert(String title, String text) async {
    if (Platform.isAndroid) return _native.showTrackerAlert(title, text);
    if (!_ready) return;
    await _plugin.show(
      id: _nextId++,
      title: title,
      body: text,
      notificationDetails: const NotificationDetails(
        iOS: DarwinNotificationDetails(presentAlert: true, presentSound: true, interruptionLevel: InterruptionLevel.timeSensitive),
      ),
    );
  }

  Future<void> countdown(String title, String text) async {
    if (Platform.isAndroid) return _native.showCountdown(title, text);
  }

  Future<void> clearCountdown() async {
    if (Platform.isAndroid) return _native.clearCountdown();
  }
}
