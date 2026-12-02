import 'dart:async';
import 'dart:math' as math;

import 'package:sensors_plus/sensors_plus.dart';

import '../core/constants.dart';

/// Détection de secousse : 3 secousses fortes (> 2,5 g) en moins de 3 secondes.
class ShakeDetector {
  int _timestamp = 0;
  int _count = 0;

  bool process(double x, double y, double z, int timestampMs) {
    const g = 9.80665;
    final force = math.sqrt(x * x + y * y + z * z) / g;
    if (force <= K.shakeThresholdG) return false;
    if (_timestamp + K.shakeSlopTimeMs > timestampMs) return false;
    if (_timestamp + 3000 < timestampMs) _count = 0;
    _timestamp = timestampMs;
    _count++;
    if (_count >= K.shakeCountThreshold) {
      _count = 0;
      return true;
    }
    return false;
  }

  void reset() {
    _count = 0;
    _timestamp = 0;
  }
}

enum FallState { monitoring, freefall, impact, confirmed }

/// Détection de chute : chute libre, puis impact violent, puis immobilité.
class FallDetector {
  FallState _state = FallState.monitoring;
  int _freefallAt = 0, _impactAt = 0;
  final _samples = <double>[];

  FallState get state => _state;

  FallState process(double x, double y, double z, int timestampMs) {
    final magnitude = math.sqrt(x * x + y * y + z * z);
    switch (_state) {
      case FallState.monitoring:
        if (magnitude <= K.fallFreefallThreshold) {
          _state = FallState.freefall;
          _freefallAt = timestampMs;
        }
      case FallState.freefall:
        if (timestampMs - _freefallAt > K.fallFreefallWindowMs) {
          _state = FallState.monitoring;
        } else if (magnitude >= K.fallImpactThreshold) {
          _state = FallState.impact;
          _impactAt = timestampMs;
          _samples.clear();
        }
      case FallState.impact:
        _samples.add(magnitude);
        if (timestampMs - _impactAt >= K.fallImmobilityWindowMs) {
          _state = _stdDev(_samples) <= K.fallImmobilityThreshold ? FallState.confirmed : FallState.monitoring;
        }
      case FallState.confirmed:
        break;
    }
    return _state;
  }

  void reset() {
    _state = FallState.monitoring;
    _freefallAt = 0;
    _impactAt = 0;
    _samples.clear();
  }

  static double _stdDev(List<double> s) {
    if (s.isEmpty) return 0;
    final mean = s.reduce((a, b) => a + b) / s.length;
    final variance = s.map((v) => (v - mean) * (v - mean)).reduce((a, b) => a + b) / s.length;
    return math.sqrt(variance);
  }
}

/// Écoute l'accéléromètre et signale secousses et chutes.
class MotionMonitor {
  MotionMonitor({required this.onShake, required this.onFall});

  final void Function() onShake;
  final void Function() onFall;
  final _shake = ShakeDetector();
  final _fall = FallDetector();
  StreamSubscription<AccelerometerEvent>? _sub;
  bool _shakeOn = false, _fallOn = false;

  bool get running => _sub != null;

  void start({required bool shake, required bool fall}) {
    _shakeOn = shake;
    _fallOn = fall;
    if (!shake && !fall) {
      stop();
      return;
    }
    if (_sub != null) return;
    _shake.reset();
    _fall.reset();
    _sub = accelerometerEventStream(samplingPeriod: SensorInterval.gameInterval).listen(
      (e) {
        final now = DateTime.now().millisecondsSinceEpoch;
        if (_shakeOn && _shake.process(e.x, e.y, e.z, now)) onShake();
        if (_fallOn && _fall.process(e.x, e.y, e.z, now) == FallState.confirmed) {
          _fall.reset();
          onFall();
        }
      },
      onError: (_) {},
      cancelOnError: false,
    );
  }

  void stop() {
    _sub?.cancel();
    _sub = null;
  }
}
