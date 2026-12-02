/// Constantes de l'application (reprises de la version Android native).
class K {
  K._();

  static const appName = 'SafeTrack';
  static const databaseName = 'safetrack_local.db';

  // Session / sécurité
  static const minPasswordLength = 8;
  static const maxFailedAttempts = 5;

  // Alerte
  static const sosCountdownSeconds = 5;
  static const autoCountdownSeconds = 10;
  static const firstFixTimeout = Duration(seconds: 15);
  static const audioSegment = Duration(seconds: 30);
  static const defaultSmsUpdateMinutes = 2;
  static const smsMinMoveMeters = 30.0;
  static const smsForceUpdateMinutes = 10;
  static const minFreeSpaceBytes = 20 * 1024 * 1024;

  // Détection de chute (m/s²)
  static const fallFreefallThreshold = 2.0;
  static const fallImpactThreshold = 25.0;
  static const fallImmobilityThreshold = 2.0;
  static const fallFreefallWindowMs = 500;
  static const fallImmobilityWindowMs = 2000;

  // Détection de secousse
  static const shakeThresholdG = 2.5;
  static const shakeSlopTimeMs = 500;
  static const shakeCountThreshold = 3;

  // Balises Bluetooth
  static const blePeriod = Duration(seconds: 60);
  static const bleScanDuration = Duration(seconds: 12);
  static const bleLostAfter = Duration(minutes: 3);

  // Trackers
  static const defaultTrackerRadius = 100.0;

  // Numéro des secours (117 : police au Togo)
  static const defaultEmergencyNumber = '117';

  /// Centre par défaut de la carte : Lomé
  static const defaultMapLat = 6.1319;
  static const defaultMapLon = 1.2228;

  // Types d'alerte
  static const typeManuel = 'manuel';
  static const typeSecousse = 'secousse';
  static const typeChute = 'chute';
  static const typeDeplacement = 'deplacement_suspect';
}
