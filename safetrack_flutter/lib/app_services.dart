import 'data/database.dart';
import 'data/repositories.dart';
import 'data/settings.dart';
import 'platform/native_bridge.dart';
import 'security/evidence_crypto.dart';
import 'services/alert_engine.dart';
import 'services/alert_notifier.dart';
import 'services/ble_service.dart';
import 'services/emergency_trigger.dart';
import 'services/evidence_exporter.dart';
import 'services/local_notifications.dart';
import 'services/location_service.dart';
import 'services/sound_effects.dart';

/// Toutes les briques de l'application, créées une seule fois au démarrage.
class AppServices {
  AppServices._({
    required this.settings,
    required this.db,
    required this.native,
    required this.auth,
    required this.users,
    required this.contacts,
    required this.trackers,
    required this.alerts,
    required this.notifier,
    required this.location,
    required this.sounds,
    required this.notifications,
    required this.ble,
    required this.engine,
    required this.trigger,
    required this.exporter,
  });

  final Settings settings;
  final AppDatabase db;
  final NativeBridge native;
  final AuthRepository auth;
  final UserRepository users;
  final ContactRepository contacts;
  final TrackerRepository trackers;
  final AlertRepository alerts;
  final AlertNotifier notifier;
  final LocationService location;
  final SoundEffects sounds;
  final LocalNotifications notifications;
  final BleScanner ble;
  final AlertEngine engine;
  final EmergencyTrigger trigger;
  final EvidenceExporter exporter;

  static Future<AppServices> create() async {
    final settings = await Settings.load();
    final db = await AppDatabase.open(await settings.databaseKey());
    final crypto = EvidenceCrypto(await settings.evidenceKey());
    final native = NativeBridge();
    final contacts = ContactRepository(db, settings);
    final trackers = TrackerRepository(db, settings);
    final alerts = AlertRepository(db, settings);
    final notifier = AlertNotifier(db, native, contacts);
    final location = LocationService();
    final sounds = SoundEffects(settings, native);
    final notifications = LocalNotifications(native);
    await notifications.init();
    final ble = BleScanner();
    final engine = AlertEngine(
      db: db,
      settings: settings,
      alerts: alerts,
      trackers: trackers,
      notifier: notifier,
      native: native,
      location: location,
      crypto: crypto,
      notifications: notifications,
      bleScanner: ble,
    );
    final trigger = EmergencyTrigger(engine, alerts, settings, native, sounds, notifications);
    final services = AppServices._(
      settings: settings,
      db: db,
      native: native,
      auth: AuthRepository(db, settings),
      users: UserRepository(db, settings),
      contacts: contacts,
      trackers: trackers,
      alerts: alerts,
      notifier: notifier,
      location: location,
      sounds: sounds,
      notifications: notifications,
      ble: ble,
      engine: engine,
      trigger: trigger,
      exporter: EvidenceExporter(db, settings, alerts, crypto),
    );
    engine.init();
    // Rejoue les événements reçus pendant le démarrage (SMS envoyés, bouton SOS…)
    await native.ready();
    return services;
  }
}
