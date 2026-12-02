import 'dart:math' as math;

import 'package:intl/intl.dart';

import 'constants.dart';

/// Date/heure courante au format ISO 8601 UTC (stockage).
String nowIso() => DateTime.now().toUtc().toIso8601String();

DateTime? parseIso(String? iso) => iso == null ? null : DateTime.tryParse(iso)?.toLocal();

/// 16/11/2026 10:44:20
String displayDate(String? iso) {
  final d = parseIso(iso);
  if (d == null) return '-';
  return DateFormat('dd/MM/yyyy HH:mm:ss').format(d);
}

String displayTime(DateTime d) => DateFormat('HH:mm').format(d);

/// 01:05 ou 1:02:03
String formatDuration(Duration d) {
  final h = d.inHours;
  final m = d.inMinutes.remainder(60).toString().padLeft(2, '0');
  final s = d.inSeconds.remainder(60).toString().padLeft(2, '0');
  return h > 0 ? '$h:$m:$s' : '$m:$s';
}

String mapsLink(double lat, double lon) =>
    'https://maps.google.com/?q=${lat.toStringAsFixed(6)},${lon.toStringAsFixed(6)}';

String alertTypeLabel(String type) {
  switch (type) {
    case K.typeManuel:
      return 'SOS manuel';
    case K.typeSecousse:
      return 'Secousse détectée';
    case K.typeChute:
      return 'Chute détectée';
    case K.typeDeplacement:
      return 'Déplacement suspect';
    default:
      return type;
  }
}

String formatDistance(double meters) =>
    meters < 1000 ? '${meters.round()} m' : '${(meters / 1000).toStringAsFixed(1).replaceAll('.', ',')} km';

/// Distance en mètres entre deux points (formule de Haversine).
double distanceMeters(double lat1, double lon1, double lat2, double lon2) {
  const r = 6371000.0;
  double rad(double d) => d * math.pi / 180;
  final dLat = rad(lat2 - lat1);
  final dLon = rad(lon2 - lon1);
  final a = math.sin(dLat / 2) * math.sin(dLat / 2) +
      math.cos(rad(lat1)) * math.cos(rad(lat2)) * math.sin(dLon / 2) * math.sin(dLon / 2);
  return 2 * r * math.atan2(math.sqrt(a), math.sqrt(1 - a));
}

/// Garde uniquement les chiffres et le « + » d'un numéro.
String cleanPhone(String input) => input.trim().replaceAll(RegExp(r'[^0-9+]'), '');
