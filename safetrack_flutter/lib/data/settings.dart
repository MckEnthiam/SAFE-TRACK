import 'package:flutter/foundation.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';

import '../core/constants.dart';
import '../security/password_hasher.dart';

/// Session locale et préférences, conservées dans le coffre sécurisé du téléphone
/// (Android Keystore / Trousseau iOS). Les valeurs sont chargées en mémoire au démarrage.
class Settings extends ChangeNotifier {
  Settings._(this._storage, this._cache);

  final FlutterSecureStorage _storage;
  final Map<String, String> _cache;

  static const _storageOptions = FlutterSecureStorage(
    iOptions: IOSOptions(accessibility: KeychainAccessibility.first_unlock_this_device),
  );

  static Future<Settings> load() async {
    const storage = _storageOptions;
    Map<String, String> values = {};
    for (var attempt = 0; attempt < 3; attempt++) {
      try {
        values = await storage.readAll();
        break;
      } catch (_) {
        // Le coffre peut échouer de façon transitoire juste après le démarrage : on réessaie.
        await Future<void>.delayed(Duration(milliseconds: 150 * (attempt + 1)));
      }
    }
    return Settings._(storage, Map.of(values));
  }

  String? _get(String key) => _cache[key];

  void _set(String key, String? value) {
    if (value == null) {
      _cache.remove(key);
      _storage.delete(key: key).catchError((_) {});
    } else {
      _cache[key] = value;
      _storage.write(key: key, value: value).catchError((_) {});
    }
    notifyListeners();
  }

  /// Écriture confirmée sur le disque (clés critiques).
  Future<void> _setNow(String key, String value) async {
    _cache[key] = value;
    await _storage.write(key: key, value: value);
  }

  // ------------------------------------------------------------------ Clés de chiffrement

  /// Phrase de passe (256 bits aléatoires) de la base SQLCipher, générée au premier lancement.
  Future<String> databaseKey() async {
    final existing = _get('db_passphrase');
    if (existing != null) return existing;
    final key = toHex(PasswordHasher.randomBytes(32));
    await _setNow('db_passphrase', key);
    return key;
  }

  /// Clé AES-256 des preuves audio.
  Future<Uint8List> evidenceKey() async {
    final existing = _get('evidence_key');
    if (existing != null) return fromHex(existing);
    final key = PasswordHasher.randomBytes(32);
    await _setNow('evidence_key', toHex(key));
    return key;
  }

  // ------------------------------------------------------------------ Session

  String? get userId => _get('user_id');
  bool get isLoggedIn => userId != null;

  void openSession(String id) => _set('user_id', id);
  void clearSession() => _set('user_id', null);

  bool get consentDone => _get('consent_done_${userId ?? ''}') == '1';
  set consentDone(bool v) => _set('consent_done_${userId ?? ''}', v ? '1' : null);

  // ------------------------------------------------------------------ Préférences

  bool _bool(String key, bool def) => (_get(key) ?? (def ? '1' : '0')) == '1';

  bool get shakeEnabled => _bool('shake_enabled', true);
  set shakeEnabled(bool v) => _set('shake_enabled', v ? '1' : '0');

  bool get fallEnabled => _bool('fall_enabled', true);
  set fallEnabled(bool v) => _set('fall_enabled', v ? '1' : '0');

  /// Protection en arrière-plan : détection secousse/chute et balises Bluetooth écran éteint.
  bool get guardEnabled => _bool('guard_enabled', false);
  set guardEnabled(bool v) => _set('guard_enabled', v ? '1' : '0');

  bool get soundEffects => _bool('sound_effects', true);
  set soundEffects(bool v) => _set('sound_effects', v ? '1' : '0');

  /// Intervalle minimal entre deux SMS de position pendant une alerte.
  int get smsIntervalMinutes => int.tryParse(_get('sms_interval') ?? '') ?? K.defaultSmsUpdateMinutes;
  set smsIntervalMinutes(int v) => _set('sms_interval', v.clamp(1, 60).toString());

  String get emergencyNumber => _get('emergency_number') ?? K.defaultEmergencyNumber;
  set emergencyNumber(String v) {
    final clean = v.replaceAll(RegExp(r'[^0-9+]'), '');
    _set('emergency_number', clean.isEmpty ? K.defaultEmergencyNumber : (clean.length > 16 ? clean.substring(0, 16) : clean));
  }

  // ------------------------------------------------------------------ Anti force brute

  /// Secondes restantes avant de pouvoir réessayer (0 si aucun blocage).
  int lockRemainingSeconds(String key) {
    final until = int.tryParse(_get('lock_until_$key') ?? '') ?? 0;
    final ms = until - DateTime.now().millisecondsSinceEpoch;
    return ms <= 0 ? 0 : (ms + 999) ~/ 1000;
  }

  /// Enregistre un échec ; au-delà de 5, bloque avec un délai qui double (30 s … 15 min).
  void registerFailure(String key) {
    final failures = (int.tryParse(_get('failures_$key') ?? '') ?? 0) + 1;
    _set('failures_$key', '$failures');
    if (failures >= K.maxFailedAttempts) {
      final steps = (failures - K.maxFailedAttempts).clamp(0, 5);
      final delayMs = (30000 << steps).clamp(0, 15 * 60000);
      _set('lock_until_$key', '${DateTime.now().millisecondsSinceEpoch + delayMs}');
    }
  }

  void clearFailures(String key) {
    _set('failures_$key', null);
    _set('lock_until_$key', null);
  }
}
