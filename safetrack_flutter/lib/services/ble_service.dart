import 'dart:async';
import 'dart:io';

import 'package:flutter_reactive_ble/flutter_reactive_ble.dart';
import 'package:permission_handler/permission_handler.dart';

import '../core/constants.dart';
import '../data/models.dart';
import '../data/repositories.dart';
import 'location_service.dart';

class BleDevice {
  final String id, name;
  final int rssi;
  BleDevice(this.id, this.name, this.rssi);
}

/// Recherche des balises Bluetooth (porte-clés anti-perte « iTag », balises génériques).
class BleScanner {
  final _ble = FlutterReactiveBle();

  List<Permission> get permissions => Platform.isAndroid
      ? [Permission.bluetoothScan, Permission.bluetoothConnect, Permission.locationWhenInUse]
      : [Permission.bluetooth];

  /// Raison pour laquelle la recherche est impossible, ou null si elle peut démarrer.
  Future<String?> unavailableReason() async {
    if (Platform.isAndroid) {
      if (!await Permission.bluetoothScan.isGranted) return "Autorisez l'accès aux appareils à proximité.";
    }
    final status = await _ble.statusStream.firstWhere((s) => s != BleStatus.unknown).timeout(
          const Duration(seconds: 3),
          onTimeout: () => BleStatus.unknown,
        );
    switch (status) {
      case BleStatus.ready:
        return null;
      case BleStatus.poweredOff:
        return 'Activez le Bluetooth du téléphone.';
      case BleStatus.unsupported:
        return "Ce téléphone ne prend pas en charge le Bluetooth basse consommation.";
      case BleStatus.unauthorized:
        return "L'accès au Bluetooth n'est pas autorisé.";
      case BleStatus.locationServicesDisabled:
        return 'Activez la localisation du téléphone pour rechercher les balises.';
      case BleStatus.unknown:
        return 'Bluetooth indisponible pour le moment. Réessayez.';
    }
  }

  Stream<BleDevice> scan() => _ble
      .scanForDevices(withServices: const [], scanMode: ScanMode.lowLatency)
      .map((d) => BleDevice(d.id.toUpperCase(), d.name.isEmpty ? 'Appareil sans nom' : d.name, d.rssi));
}

/// Surveillance des balises en mode protection : un balayage court chaque minute ;
/// une balise armée non captée depuis 3 minutes déclenche une alerte « déplacement suspect ».
class BleTrackerMonitor {
  BleTrackerMonitor(this._scanner, this._trackers, this._location, this._onLost);

  final BleScanner _scanner;
  final TrackerRepository _trackers;
  final LocationService _location;
  final Future<void> Function(Tracker tracker) _onLost;

  Timer? _timer;
  final _lastSeen = <String, DateTime>{};
  bool _scanning = false;

  bool get running => _timer != null;

  void start() {
    if (_timer != null) return;
    _lastSeen.clear();
    _tick();
    _timer = Timer.periodic(K.blePeriod, (_) => _tick());
  }

  void stop() {
    _timer?.cancel();
    _timer = null;
  }

  Future<void> _tick() async {
    if (_scanning) return;
    final watched = (await _trackers.bleTrackers()).where((t) => t.arme).toList();
    if (watched.isEmpty) return;
    if (await _scanner.unavailableReason() != null) return;
    _scanning = true;
    final now = DateTime.now();
    for (final t in watched) {
      _lastSeen.putIfAbsent(t.id, () => now);
    }
    final byAddress = {for (final t in watched) t.adresseBle!.toUpperCase(): t};
    final seen = <String>{};
    StreamSubscription<BleDevice>? sub;
    try {
      sub = _scanner.scan().listen((d) => seen.add(d.id), onError: (_) {});
      await Future<void>.delayed(K.bleScanDuration);
    } finally {
      await sub?.cancel();
      _scanning = false;
    }
    final pos = seen.isEmpty ? null : await _location.current(timeout: const Duration(seconds: 5));
    for (final entry in byAddress.entries) {
      final t = entry.value;
      if (seen.contains(entry.key)) {
        _lastSeen[t.id] = DateTime.now();
        await _trackers.reportBluetoothSeen(t.id, pos?.latitude, pos?.longitude);
      } else if (DateTime.now().difference(_lastSeen[t.id] ?? now) >= K.bleLostAfter && !t.outOfZone) {
        await _onLost(t);
      }
    }
  }
}
