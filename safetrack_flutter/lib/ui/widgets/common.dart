import 'dart:io';

import 'package:material_ui/material_ui.dart';
import 'package:flutter/services.dart';
import 'package:permission_handler/permission_handler.dart';

import '../../data/repositories.dart';

/// Message d'erreur lisible pour l'utilisateur.
String errorText(Object e) => e is AppError ? e.message : 'Une erreur est survenue. Réessayez.';

void showSnack(BuildContext context, String message, {bool error = false}) {
  final messenger = ScaffoldMessenger.maybeOf(context);
  if (messenger == null) return;
  messenger
    ..hideCurrentSnackBar()
    ..showSnackBar(SnackBar(
      content: Text(message),
      backgroundColor: error ? Theme.of(context).colorScheme.error : null,
    ));
}

/// Exécute une action asynchrone et affiche l'erreur éventuelle.
Future<bool> runGuarded(BuildContext context, Future<void> Function() action, {String? success}) async {
  try {
    await action();
    if (success != null && context.mounted) showSnack(context, success);
    return true;
  } catch (e) {
    if (context.mounted) showSnack(context, errorText(e), error: true);
    return false;
  }
}

class SectionTitle extends StatelessWidget {
  const SectionTitle(this.text, {super.key});
  final String text;

  @override
  Widget build(BuildContext context) => Padding(
        padding: const EdgeInsets.only(top: 8, bottom: 4),
        child: Text(text, style: Theme.of(context).textTheme.titleMedium?.copyWith(fontWeight: FontWeight.bold)),
      );
}

class InfoCard extends StatelessWidget {
  const InfoCard({super.key, required this.text, this.icon = Icons.info_outline, this.color, this.onColor, this.action});

  final String text;
  final IconData icon;
  final Color? color, onColor;
  final Widget? action;

  @override
  Widget build(BuildContext context) {
    final cs = Theme.of(context).colorScheme;
    return Card(
      elevation: 0,
      color: color ?? cs.secondaryContainer,
      child: Padding(
        padding: const EdgeInsets.all(14),
        child: Row(
          children: [
            Icon(icon, color: onColor ?? cs.onSecondaryContainer),
            const SizedBox(width: 12),
            Expanded(child: Text(text, style: TextStyle(color: onColor ?? cs.onSecondaryContainer))),
            ?action,
          ],
        ),
      ),
    );
  }
}

class EmptyState extends StatelessWidget {
  const EmptyState({super.key, required this.icon, required this.title, required this.text, this.action});

  final IconData icon;
  final String title, text;
  final Widget? action;

  @override
  Widget build(BuildContext context) {
    final cs = Theme.of(context).colorScheme;
    return Center(
      child: Padding(
        padding: const EdgeInsets.all(32),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Icon(icon, size: 64, color: cs.outline),
            const SizedBox(height: 16),
            Text(title, style: Theme.of(context).textTheme.titleMedium, textAlign: TextAlign.center),
            const SizedBox(height: 8),
            Text(text, textAlign: TextAlign.center, style: TextStyle(color: cs.onSurfaceVariant)),
            if (action != null) ...[const SizedBox(height: 16), action!],
          ],
        ),
      ),
    );
  }
}

/// Champ mot de passe avec bouton afficher/masquer.
class PasswordField extends StatefulWidget {
  const PasswordField({super.key, required this.controller, this.label = 'Mot de passe', this.onSubmitted, this.autofocus = false});

  final TextEditingController controller;
  final String label;
  final ValueChanged<String>? onSubmitted;
  final bool autofocus;

  @override
  State<PasswordField> createState() => _PasswordFieldState();
}

class _PasswordFieldState extends State<PasswordField> {
  bool _hidden = true;

  @override
  Widget build(BuildContext context) => TextField(
        controller: widget.controller,
        obscureText: _hidden,
        autofocus: widget.autofocus,
        autocorrect: false,
        enableSuggestions: false,
        onSubmitted: widget.onSubmitted,
        decoration: InputDecoration(
          labelText: widget.label,
          suffixIcon: IconButton(
            icon: Icon(_hidden ? Icons.visibility : Icons.visibility_off),
            tooltip: _hidden ? 'Afficher' : 'Masquer',
            onPressed: () => setState(() => _hidden = !_hidden),
          ),
        ),
      );
}

/// Demande le mot de passe ; retourne null si annulé.
Future<String?> askPassword(BuildContext context, {required String title, String? message, String confirm = 'Confirmer'}) {
  final ctrl = TextEditingController();
  return showDialog<String>(
    context: context,
    builder: (ctx) => AlertDialog(
      title: Text(title),
      content: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          if (message != null) ...[Text(message), const SizedBox(height: 16)],
          PasswordField(controller: ctrl, autofocus: true, onSubmitted: (v) => Navigator.pop(ctx, v)),
        ],
      ),
      actions: [
        TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Annuler')),
        FilledButton(onPressed: () => Navigator.pop(ctx, ctrl.text), child: Text(confirm)),
      ],
    ),
  );
}

Future<bool> confirmDialog(BuildContext context,
    {required String title, required String message, String confirm = 'Confirmer', bool destructive = false}) async {
  final r = await showDialog<bool>(
    context: context,
    builder: (ctx) => AlertDialog(
      title: Text(title),
      content: Text(message),
      actions: [
        TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('Annuler')),
        FilledButton(
          style: destructive ? FilledButton.styleFrom(backgroundColor: Theme.of(ctx).colorScheme.error) : null,
          onPressed: () => Navigator.pop(ctx, true),
          child: Text(confirm),
        ),
      ],
    ),
  );
  return r ?? false;
}

/// Code de récupération affiché une seule fois.
Future<void> showRecoveryCode(BuildContext context, String code) => showDialog<void>(
      context: context,
      barrierDismissible: false,
      builder: (ctx) => AlertDialog(
        title: const Text('Code de récupération'),
        content: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            const Text(
                "Notez ce code et gardez-le en lieu sûr. Il est le seul moyen de réinitialiser votre mot de passe en cas d'oubli. Il ne sera plus affiché."),
            const SizedBox(height: 20),
            SelectableText(code,
                style: Theme.of(ctx).textTheme.headlineSmall?.copyWith(fontFamily: 'monospace', fontWeight: FontWeight.bold)),
            TextButton.icon(
              icon: const Icon(Icons.copy),
              label: const Text('Copier'),
              onPressed: () {
                Clipboard.setData(ClipboardData(text: code));
                showSnack(ctx, 'Code copié');
              },
            ),
          ],
        ),
        actions: [FilledButton(onPressed: () => Navigator.pop(ctx), child: const Text("J'ai noté mon code"))],
      ),
    );

/// Autorisations nécessaires au fonctionnement complet de l'alerte.
List<Permission> corePermissions() => [
      Permission.locationWhenInUse,
      Permission.microphone,
      Permission.notification,
      if (Platform.isAndroid) Permission.sms,
    ];

/// Carte qui signale les autorisations manquantes et permet de les accorder.
class MissingPermissionsCard extends StatefulWidget {
  const MissingPermissionsCard({super.key});

  @override
  State<MissingPermissionsCard> createState() => _MissingPermissionsCardState();
}

class _MissingPermissionsCardState extends State<MissingPermissionsCard> with WidgetsBindingObserver {
  List<Permission> _missing = [];

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _refresh();
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    super.dispose();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed) _refresh();
  }

  Future<void> _refresh() async {
    final missing = <Permission>[];
    for (final p in corePermissions()) {
      if (!await p.isGranted) missing.add(p);
    }
    if (mounted) setState(() => _missing = missing);
  }

  String _label(Permission p) {
    if (p == Permission.locationWhenInUse) return 'localisation';
    if (p == Permission.microphone) return 'micro';
    if (p == Permission.notification) return 'notifications';
    if (p == Permission.sms) return 'SMS';
    return p.toString();
  }

  Future<void> _grant() async {
    final statuses = await _missing.request();
    if (statuses.values.any((s) => s.isPermanentlyDenied)) await openAppSettings();
    await _refresh();
  }

  @override
  Widget build(BuildContext context) {
    if (_missing.isEmpty) return const SizedBox.shrink();
    final cs = Theme.of(context).colorScheme;
    return InfoCard(
      icon: Icons.warning_amber_rounded,
      color: cs.errorContainer,
      onColor: cs.onErrorContainer,
      text: 'Autorisations manquantes : ${_missing.map(_label).join(', ')}. Sans elles, l\'alerte est incomplète.',
      action: TextButton(onPressed: _grant, child: const Text('Autoriser')),
    );
  }
}

/// Abonne l'écran à un flux de la base une seule fois (pas à chaque reconstruction).
class StreamView<T> extends StatefulWidget {
  const StreamView({super.key, required this.create, required this.builder});

  final Stream<T> Function() create;
  final Widget Function(BuildContext context, T? data, bool loading) builder;

  @override
  State<StreamView<T>> createState() => _StreamViewState<T>();
}

class _StreamViewState<T> extends State<StreamView<T>> {
  late final Stream<T> _stream = widget.create();

  @override
  Widget build(BuildContext context) => StreamBuilder<T>(
        stream: _stream,
        builder: (context, snap) => widget.builder(context, snap.data, !snap.hasData && !snap.hasError),
      );
}
