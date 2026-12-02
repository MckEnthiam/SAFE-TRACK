import '../data/settings.dart';
import '../platform/native_bridge.dart';

/// Effets sonores courts (décompte, déclenchement, annulation, fin d'alerte).
/// Ils passent par le canal « notifications » : muets en mode silencieux, pour un déclenchement discret.
class SoundEffects {
  SoundEffects(this._settings, this._native);

  final Settings _settings;
  final NativeBridge _native;

  void _play(String tone) {
    if (_settings.soundEffects) _native.playTone(tone);
  }

  /// Un bip par seconde, plus aigu sur les 3 dernières secondes.
  void countdownTick(int secondsRemaining) => _play(secondsRemaining <= 3 ? 'tick_final' : 'tick');
  void alertStarted() => _play('alert');
  void cancelled() => _play('cancel');
  void confirmed() => _play('confirm');
}
