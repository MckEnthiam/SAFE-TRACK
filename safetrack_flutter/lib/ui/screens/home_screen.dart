import 'dart:async';
import 'dart:io';

import 'package:material_ui/material_ui.dart';
import 'package:geolocator/geolocator.dart';
import 'package:provider/provider.dart';

import '../../app_services.dart';
import '../../core/constants.dart';
import '../../core/format.dart';
import '../../data/models.dart';
import '../../data/settings.dart';
import '../../services/alert_engine.dart';
import '../root.dart';
import '../widgets/common.dart';
import '../widgets/sos_button.dart';
import 'alert_screen.dart';

class HomeScreen extends StatefulWidget {
  const HomeScreen({super.key});

  @override
  State<HomeScreen> createState() => _HomeScreenState();
}

class _HomeScreenState extends State<HomeScreen> with WidgetsBindingObserver {
  String? _systemWarning;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _checkSystem();
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    super.dispose();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed) _checkSystem();
  }

  /// GPS coupé, mode avion, pas de SIM… : prévient avant qu'une alerte ne soit nécessaire.
  Future<void> _checkSystem() async {
    final s = context.read<AppServices>();
    String? warning;
    if (Platform.isAndroid) warning = await s.native.smsUnavailableReason();
    if (warning == null && await s.location.hasPermission() && !await Geolocator.isLocationServiceEnabled()) {
      warning = 'La localisation du téléphone est désactivée : votre position ne pourra pas être envoyée.';
    }
    if (mounted) setState(() => _systemWarning = warning);
  }

  Future<void> _toggleGuard(bool value) async {
    final s = context.read<AppServices>();
    s.settings.guardEnabled = value;
    await s.engine.sync();
    if (value && Platform.isAndroid && mounted && !s.engine.guarding) {
      showSnack(context, 'Accordez la localisation ou le micro pour activer la protection.', error: true);
      s.settings.guardEnabled = false;
    }
  }

  @override
  Widget build(BuildContext context) {
    final s = context.read<AppServices>();
    final settings = context.watch<Settings>();
    final engine = context.watch<AlertEngine>();
    final cs = Theme.of(context).colorScheme;

    return Scaffold(
      appBar: AppBar(title: const Text('Accueil')),
      body: StreamView<Alert?>(
        create: s.alerts.watchActive,
        builder: (context, active, _) {
          return StreamView<List<Contact>>(
            create: s.contacts.watch,
            builder: (context, contactData, contactsLoading) {
              final contacts = (contactData ?? const <Contact>[])
                  .where((c) => c.isActive && (c.droitAlertes || c.droitPosition))
                  .toList();
              return ListView(
                padding: const EdgeInsets.all(16),
                children: [
                  if (active != null)
                    Card(
                      color: cs.errorContainer,
                      child: ListTile(
                        leading: Icon(Icons.warning_rounded, color: cs.onErrorContainer),
                        title: Text('ALERTE EN COURS', style: TextStyle(color: cs.onErrorContainer, fontWeight: FontWeight.bold)),
                        subtitle: Text(alertTypeLabel(active.type), style: TextStyle(color: cs.onErrorContainer)),
                        trailing: FilledButton(
                          style: FilledButton.styleFrom(backgroundColor: cs.error),
                          onPressed: () => Navigator.of(context).push(MaterialPageRoute(
                            settings: const RouteSettings(name: ActiveAlertScreen.routeName),
                            builder: (_) => ActiveAlertScreen(alertId: active.id),
                          )),
                          child: const Text('Voir'),
                        ),
                      ),
                    )
                  else
                    Card(
                      elevation: 0,
                      color: cs.primaryContainer,
                      child: Padding(
                        padding: const EdgeInsets.all(20),
                        child: Row(
                          children: [
                            Icon(Icons.verified_user, color: cs.onPrimaryContainer),
                            const SizedBox(width: 12),
                            Text('En sécurité',
                                style: Theme.of(context).textTheme.titleLarge?.copyWith(color: cs.onPrimaryContainer, fontWeight: FontWeight.bold)),
                          ],
                        ),
                      ),
                    ),
                  const SizedBox(height: 8),
                  if (_systemWarning != null)
                    InfoCard(
                      icon: Icons.warning_amber_rounded,
                      color: cs.errorContainer,
                      onColor: cs.onErrorContainer,
                      text: _systemWarning!,
                    ),
                  const MissingPermissionsCard(),
                  if (!contactsLoading && contacts.isEmpty)
                    InfoCard(
                      icon: Icons.person_add_alt,
                      text: "Aucun contact de confiance. Ajoutez au moins un proche : c'est lui qui recevra votre alerte et votre position par SMS.",
                      action: TextButton(onPressed: () => MainShell.of(context)?.select(2), child: const Text('Ajouter')),
                    )
                  else if (contacts.isNotEmpty)
                    Padding(
                      padding: const EdgeInsets.symmetric(vertical: 4),
                      child: Text(
                        '${contacts.length} contact(s) de confiance seront prévenus par SMS',
                        textAlign: TextAlign.center,
                        style: TextStyle(color: cs.onSurfaceVariant),
                      ),
                    ),
                  const SizedBox(height: 16),
                  Center(
                    child: SosButton(
                      enabled: active == null,
                      onPressed: () => s.trigger.request(K.typeManuel),
                    ),
                  ),
                  const SizedBox(height: 24),
                  Card(
                    elevation: 0,
                    color: cs.surfaceContainerHigh,
                    child: Column(
                      children: [
                        SwitchListTile(
                          title: const Text('Détection de secousse'),
                          subtitle: const Text('Secouez fortement le téléphone 3 fois'),
                          value: settings.shakeEnabled,
                          onChanged: (v) => settings.shakeEnabled = v,
                        ),
                        const Divider(height: 1, indent: 16, endIndent: 16),
                        SwitchListTile(
                          title: const Text('Détection de chute'),
                          subtitle: const Text("Chute suivie d'une immobilité"),
                          value: settings.fallEnabled,
                          onChanged: (v) => settings.fallEnabled = v,
                        ),
                        const Divider(height: 1, indent: 16, endIndent: 16),
                        SwitchListTile(
                          title: const Text('Protection en arrière-plan'),
                          subtitle: Text(Platform.isAndroid
                              ? 'Détection active même écran éteint ou application fermée, et suivi des objets Bluetooth. Consomme un peu plus de batterie.'
                              : "Sur iPhone, la détection fonctionne quand l'application est ouverte."),
                          value: settings.guardEnabled,
                          onChanged: Platform.isAndroid ? _toggleGuard : null,
                        ),
                      ],
                    ),
                  ),
                  if (engine.guarding)
                    Padding(
                      padding: const EdgeInsets.only(top: 8),
                      child: Row(
                        mainAxisAlignment: MainAxisAlignment.center,
                        children: [
                          Icon(Icons.shield, size: 16, color: cs.primary),
                          const SizedBox(width: 6),
                          Text('Protection en arrière-plan active', style: TextStyle(color: cs.primary)),
                        ],
                      ),
                    ),
                ],
              );
            },
          );
        },
      ),
    );
  }
}
