import 'dart:async';

import 'package:dynamic_color/dynamic_color.dart';
import 'package:material_ui/material_ui.dart';
import 'package:intl/date_symbol_data_local.dart';
import 'package:provider/provider.dart';

import 'app_services.dart';
import 'ui/root.dart';
import 'ui/theme.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  await initializeDateFormatting('fr_FR');
  runApp(const SafeTrackBootstrap());
}

/// Ouvre la base chiffrée et prépare les services, puis affiche l'application.
class SafeTrackBootstrap extends StatefulWidget {
  const SafeTrackBootstrap({super.key});

  @override
  State<SafeTrackBootstrap> createState() => _SafeTrackBootstrapState();
}

class _SafeTrackBootstrapState extends State<SafeTrackBootstrap> {
  late Future<AppServices> _services = AppServices.create();

  @override
  Widget build(BuildContext context) {
    return FutureBuilder<AppServices>(
      future: _services,
      builder: (context, snap) {
        if (snap.hasData) return SafeTrackApp(services: snap.data!);
        return _Shell(
          child: snap.hasError
              ? _StartupError(onRetry: () => setState(() => _services = AppServices.create()))
              : const _Splash(),
        );
      },
    );
  }
}

class _Shell extends StatelessWidget {
  const _Shell({required this.child});
  final Widget child;

  @override
  Widget build(BuildContext context) => DynamicColorBuilder(
        builder: (light, dark) => MaterialApp(
          debugShowCheckedModeBanner: false,
          theme: buildTheme(light, Brightness.light),
          darkTheme: buildTheme(dark, Brightness.dark),
          home: child,
        ),
      );
}

class _Splash extends StatelessWidget {
  const _Splash();

  @override
  Widget build(BuildContext context) => Scaffold(
        body: Center(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              ClipRRect(borderRadius: BorderRadius.circular(24), child: Image.asset('assets/logo.png', width: 96)),
              const SizedBox(height: 24),
              const CircularProgressIndicator(),
            ],
          ),
        ),
      );
}

class _StartupError extends StatelessWidget {
  const _StartupError({required this.onRetry});
  final VoidCallback onRetry;

  @override
  Widget build(BuildContext context) => Scaffold(
        body: Center(
          child: Padding(
            padding: const EdgeInsets.all(32),
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                const Icon(Icons.lock_outline, size: 56),
                const SizedBox(height: 16),
                const Text(
                  "Impossible d'ouvrir le coffre sécurisé du téléphone. Redémarrez le téléphone puis réessayez.",
                  textAlign: TextAlign.center,
                ),
                const SizedBox(height: 16),
                FilledButton(onPressed: onRetry, child: const Text('Réessayer')),
              ],
            ),
          ),
        ),
      );
}

final navigatorKey = GlobalKey<NavigatorState>();

class SafeTrackApp extends StatelessWidget {
  const SafeTrackApp({super.key, required this.services});
  final AppServices services;

  @override
  Widget build(BuildContext context) {
    return MultiProvider(
      providers: [
        Provider<AppServices>.value(value: services),
        ChangeNotifierProvider.value(value: services.settings),
        ChangeNotifierProvider.value(value: services.engine),
        ChangeNotifierProvider.value(value: services.trigger),
      ],
      child: DynamicColorBuilder(
        builder: (light, dark) => MaterialApp(
          title: 'SafeTrack',
          navigatorKey: navigatorKey,
          debugShowCheckedModeBanner: false,
          theme: buildTheme(light, Brightness.light),
          darkTheme: buildTheme(dark, Brightness.dark),
          locale: const Locale('fr', 'FR'),
          supportedLocales: const [Locale('fr', 'FR')],
          localizationsDelegates: GlobalMaterialLocalizations.delegates,
          home: const RootGate(),
          // Les composants de paquets tiers encore basés sur flutter/material reçoivent le même thème
          // ignore: deprecated_member_use
          builder: (context, child) =>
              MaterialUiCompatibilityBridge(child: GlobalAlertLayer(navigatorKey: navigatorKey, child: child!)),
        ),
      ),
    );
  }
}
