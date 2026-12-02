import 'dart:async';
import 'dart:io';

import 'package:geolocator/geolocator.dart';

/// Accès au GPS. Sur Android, le service de premier plan de SafeTrack garde le suivi actif
/// écran éteint ; sur iOS, le mode « localisation en arrière-plan » prend le relais pendant une alerte.
class LocationService {
  Future<bool> hasPermission() async {
    final p = await Geolocator.checkPermission();
    return p == LocationPermission.always || p == LocationPermission.whileInUse;
  }

  Future<bool> isEnabled() => Geolocator.isLocationServiceEnabled();

  LocationSettings _settings({required bool background}) {
    if (Platform.isAndroid) {
      return AndroidSettings(
        accuracy: LocationAccuracy.high,
        distanceFilter: 0,
        intervalDuration: const Duration(seconds: 5),
      );
    }
    if (Platform.isIOS) {
      return AppleSettings(
        accuracy: LocationAccuracy.best,
        distanceFilter: 5,
        activityType: ActivityType.other,
        pauseLocationUpdatesAutomatically: false,
        allowBackgroundLocationUpdates: background,
        showBackgroundLocationIndicator: background,
      );
    }
    return const LocationSettings(accuracy: LocationAccuracy.high);
  }

  /// Flux de positions (toutes les ~5 s). [background] : continuer sur iOS app fermée (alerte).
  Stream<Position> stream({bool background = false}) =>
      Geolocator.getPositionStream(locationSettings: _settings(background: background));

  /// Position actuelle, ou la dernière connue si le GPS ne répond pas à temps.
  Future<Position?> current({Duration timeout = const Duration(seconds: 10)}) async {
    if (!await hasPermission()) return null;
    try {
      return await Geolocator.getCurrentPosition(
        locationSettings: LocationSettings(accuracy: LocationAccuracy.high, timeLimit: timeout),
      );
    } catch (_) {
      try {
        return await Geolocator.getLastKnownPosition();
      } catch (_) {
        return null;
      }
    }
  }
}
