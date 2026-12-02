import 'dart:async';

import 'package:material_ui/material_ui.dart';
import 'package:provider/provider.dart';

import '../app_services.dart';
import '../core/format.dart';
import '../data/settings.dart';
import '../services/emergency_trigger.dart';
import 'screens/alert_screen.dart';
import 'screens/auth_screens.dart';
import 'screens/consent_screen.dart';
import 'screens/contacts_screen.dart';
import 'screens/history_screens.dart';
import 'screens/home_screen.dart';
import 'screens/map_screen.dart';
import 'screens/profile_screen.dart';

/// Aiguillage : connexion, consentements, puis application.
class RootGate extends StatelessWidget {
  const RootGate({super.key});

  @override
  Widget build(BuildContext context) {
    final (loggedIn, consent, userId) = context.select<Settings, (bool, bool, String?)>(
      (s) => (s.isLoggedIn, s.consentDone, s.userId),
    );
    if (!loggedIn) return const LoginScreen();
    if (!consent) return ConsentScreen(key: ValueKey('consent_$userId'));
    return MainShell(key: ValueKey('shell_$userId'));
  }
}

/// Barre de navigation principale (5 onglets).
class MainShell extends StatefulWidget {
  const MainShell({super.key});

  @override
  State<MainShell> createState() => MainShellState();

  static MainShellState? of(BuildContext context) => context.findAncestorStateOfType<MainShellState>();
}

class MainShellState extends State<MainShell> {
  int _index = 0;

  void select(int i) => setState(() => _index = i);

  @override
  Widget build(BuildContext context) {
    final pages = [
      const HomeScreen(),
      const MapScreen(),
      const ContactsScreen(),
      const HistoryScreen(),
      const ProfileScreen(),
    ];
    return PopScope(
      canPop: _index == 0,
      onPopInvokedWithResult: (didPop, _) {
        if (!didPop) select(0);
      },
      child: Scaffold(
        body: pages[_index],
        bottomNavigationBar: NavigationBar(
          selectedIndex: _index,
          onDestinationSelected: select,
          destinations: const [
            NavigationDestination(icon: Icon(Icons.home_outlined), selectedIcon: Icon(Icons.home), label: 'Accueil'),
            NavigationDestination(icon: Icon(Icons.map_outlined), selectedIcon: Icon(Icons.map), label: 'Carte'),
            NavigationDestination(icon: Icon(Icons.people_outline), selectedIcon: Icon(Icons.people), label: 'Contacts'),
            NavigationDestination(icon: Icon(Icons.history), selectedIcon: Icon(Icons.history), label: 'Historique'),
            NavigationDestination(icon: Icon(Icons.person_outline), selectedIcon: Icon(Icons.person), label: 'Profil'),
          ],
        ),
      ),
    );
  }
}

/// Couche globale : décompte annulable visible partout, et ouverture de l'écran d'alerte.
class GlobalAlertLayer extends StatefulWidget {
  const GlobalAlertLayer({super.key, required this.child, required this.navigatorKey});

  final Widget child;
  final GlobalKey<NavigatorState> navigatorKey;

  @override
  State<GlobalAlertLayer> createState() => _GlobalAlertLayerState();
}

class _GlobalAlertLayerState extends State<GlobalAlertLayer> {
  StreamSubscription<String>? _started, _errors;

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    if (_started != null) return;
    final trigger = context.read<AppServices>().trigger;
    _started = trigger.started.listen(openActiveAlert);
    _errors = trigger.errors.listen((msg) {
      final ctx = widget.navigatorKey.currentContext;
      if (ctx != null && ctx.mounted) {
        ScaffoldMessenger.maybeOf(ctx)?.showSnackBar(SnackBar(content: Text(msg)));
      }
    });
  }

  void openActiveAlert(String alertId) {
    final nav = widget.navigatorKey.currentState;
    if (nav == null) return;
    var alreadyOpen = false;
    nav.popUntil((route) {
      if (route.settings.name == ActiveAlertScreen.routeName) alreadyOpen = true;
      return true;
    });
    if (alreadyOpen) return;
    nav.push(MaterialPageRoute(
      settings: const RouteSettings(name: ActiveAlertScreen.routeName),
      builder: (_) => ActiveAlertScreen(alertId: alertId),
    ));
  }

  @override
  void dispose() {
    _started?.cancel();
    _errors?.cancel();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final trigger = context.watch<EmergencyTrigger>();
    final pending = trigger.pending;
    return Stack(
      children: [
        widget.child,
        if (pending != null) _CountdownOverlay(pending: pending, onCancel: trigger.cancel),
        if (trigger.isStarting)
          const ColoredBox(color: Color(0x88000000), child: Center(child: CircularProgressIndicator())),
      ],
    );
  }
}

class _CountdownOverlay extends StatelessWidget {
  const _CountdownOverlay({required this.pending, required this.onCancel});

  final PendingTrigger pending;
  final VoidCallback onCancel;

  @override
  Widget build(BuildContext context) {
    final cs = Theme.of(context).colorScheme;
    final progress = pending.secondsRemaining / pending.total;
    return Material(
      color: Colors.black.withValues(alpha: 0.6),
      child: Center(
        child: Card(
          margin: const EdgeInsets.all(32),
          child: Padding(
            padding: const EdgeInsets.fromLTRB(24, 28, 24, 20),
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                Text("Déclenchement de l'alerte", style: Theme.of(context).textTheme.titleLarge),
                const SizedBox(height: 4),
                Text(alertTypeLabel(pending.type), style: TextStyle(color: cs.onSurfaceVariant)),
                const SizedBox(height: 24),
                SizedBox.square(
                  dimension: 140,
                  child: Stack(
                    fit: StackFit.expand,
                    children: [
                      TweenAnimationBuilder<double>(
                        tween: Tween(begin: progress, end: (pending.secondsRemaining - 1) / pending.total),
                        duration: const Duration(seconds: 1),
                        key: ValueKey(pending.secondsRemaining),
                        builder: (_, v, _) => CircularProgressIndicator(
                          value: v.clamp(0, 1),
                          strokeWidth: 10,
                          color: cs.error,
                          backgroundColor: cs.errorContainer,
                        ),
                      ),
                      Center(
                        child: Text('${pending.secondsRemaining}',
                            style: Theme.of(context).textTheme.displayLarge?.copyWith(color: cs.error, fontWeight: FontWeight.bold)),
                      ),
                    ],
                  ),
                ),
                const SizedBox(height: 24),
                const Text('Vos contacts seront prévenus par SMS avec votre position.', textAlign: TextAlign.center),
                const SizedBox(height: 20),
                SizedBox(
                  width: double.infinity,
                  height: 56,
                  child: FilledButton.tonal(
                    onPressed: onCancel,
                    child: const Text('Annuler', style: TextStyle(fontSize: 18, fontWeight: FontWeight.bold)),
                  ),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

/// Raccourci : ouvre le détail d'une alerte.
void openAlertDetail(BuildContext context, String alertId) =>
    Navigator.of(context).push(MaterialPageRoute(builder: (_) => AlertDetailScreen(alertId: alertId)));
