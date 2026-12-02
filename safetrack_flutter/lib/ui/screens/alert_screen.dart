import 'dart:async';
import 'dart:io';

import 'package:material_ui/material_ui.dart';
import 'package:provider/provider.dart';
import 'package:url_launcher/url_launcher.dart';

import '../../app_services.dart';
import '../../core/format.dart';
import '../../data/models.dart';
import '../../data/settings.dart';
import '../widgets/common.dart';
import 'map_screen.dart';

/// Écran de l'alerte en cours : position partagée, audio, SMS, appel des secours, fin d'alerte.
class ActiveAlertScreen extends StatefulWidget {
  const ActiveAlertScreen({super.key, required this.alertId});

  static const routeName = '/alerte';
  final String alertId;

  @override
  State<ActiveAlertScreen> createState() => _ActiveAlertScreenState();
}

class _ActiveAlertScreenState extends State<ActiveAlertScreen> {
  Timer? _ticker;
  bool _ending = false;
  String? _error;

  @override
  void initState() {
    super.initState();
    _ticker = Timer.periodic(const Duration(seconds: 1), (_) {
      if (mounted) setState(() {});
    });
    // Si l'application a été fermée pendant l'alerte, le suivi est relancé
    WidgetsBinding.instance.addPostFrameCallback((_) => context.read<AppServices>().engine.sync());
  }

  @override
  void dispose() {
    _ticker?.cancel();
    super.dispose();
  }

  Future<void> _end() async {
    final s = context.read<AppServices>();
    final pwd = await askPassword(context,
        title: "Confirmer la fin de l'alerte", message: "Pour terminer l'alerte, veuillez vous authentifier.");
    if (pwd == null || !mounted) return;
    setState(() {
      _ending = true;
      _error = null;
    });
    try {
      if (!await s.auth.verifyPassword(pwd)) {
        s.sounds.cancelled();
        setState(() => _error = "Mot de passe incorrect : l'alerte continue.");
        return;
      }
      await s.engine.endAlert(widget.alertId);
      s.sounds.confirmed();
      if (mounted) {
        showSnack(context, 'Alerte terminée. Vos contacts sont prévenus.');
        Navigator.of(context).pop();
      }
    } catch (e) {
      if (mounted) setState(() => _error = errorText(e));
    } finally {
      if (mounted) setState(() => _ending = false);
    }
  }

  Future<void> _callEmergency(String number) async {
    final uri = Uri(scheme: 'tel', path: number);
    if (!await launchUrl(uri) && mounted) showSnack(context, "Impossible d'ouvrir le téléphone", error: true);
  }

  Future<void> _resendIos(AlertDetail d) async {
    final s = context.read<AppServices>();
    final last = d.positions.isEmpty ? null : d.positions.last;
    await s.notifier.notifyStart(d.alert, last?.latitude, last?.longitude, last?.precision);
  }

  @override
  Widget build(BuildContext context) {
    final s = context.read<AppServices>();
    final emergency = context.select<Settings, String>((x) => x.emergencyNumber);
    final cs = Theme.of(context).colorScheme;

    return StreamView<AlertDetail?>(
      create: () => s.alerts.watchDetail(widget.alertId),
      builder: (context, d, loading) {
        if (loading) return const Scaffold(body: Center(child: CircularProgressIndicator()));
        if (d == null) {
          return Scaffold(appBar: AppBar(), body: const Center(child: Text('Alerte introuvable')));
        }
        final ended = !d.alert.isActive;
        final start = parseIso(d.alert.dateDebut) ?? DateTime.now();
        final end = parseIso(d.alert.dateFin) ?? DateTime.now();
        final last = d.positions.isEmpty ? null : d.positions.last;
        final smsByContact = <String, List<AlertNotification>>{};
        for (final n in d.notifications.where((n) => n.canal == 'sms')) {
          smsByContact.putIfAbsent(n.contactNom, () => []).add(n);
        }
        final startSent = d.notifications.any((n) => n.type == 'debut' && n.statut == 'envoyee');

        return Scaffold(
          appBar: AppBar(
            title: const Text('Alerte en cours'),
            backgroundColor: ended ? null : cs.errorContainer,
            foregroundColor: ended ? null : cs.onErrorContainer,
          ),
          body: ListView(
            padding: const EdgeInsets.all(16),
            children: [
              Card(
                color: ended ? cs.surfaceContainerHigh : cs.error,
                child: Padding(
                  padding: const EdgeInsets.all(20),
                  child: Column(
                    children: [
                      Text(ended ? 'ALERTE TERMINÉE' : 'ALERTE EN COURS',
                          style: Theme.of(context).textTheme.titleLarge?.copyWith(
                              color: ended ? cs.onSurface : cs.onError, fontWeight: FontWeight.w900, letterSpacing: 1)),
                      const SizedBox(height: 4),
                      Text(alertTypeLabel(d.alert.type), style: TextStyle(color: ended ? cs.onSurfaceVariant : cs.onError)),
                      const SizedBox(height: 12),
                      Text(formatDuration(end.difference(start)),
                          style: Theme.of(context).textTheme.displaySmall?.copyWith(
                              color: ended ? cs.onSurface : cs.onError, fontFeatures: const [FontFeature.tabularFigures()])),
                    ],
                  ),
                ),
              ),
              if (_error != null) ...[
                const SizedBox(height: 8),
                InfoCard(icon: Icons.error_outline, text: _error!, color: cs.errorContainer, onColor: cs.onErrorContainer),
              ],
              const SizedBox(height: 8),
              _StatusTile(
                icon: Icons.my_location,
                title: 'Position partagée (${d.positions.length} points)',
                subtitle: last == null
                    ? 'Recherche du signal GPS…'
                    : 'Dernière : ${displayDate(last.horodatage)}${last.precision != null ? ' • ±${last.precision!.round()} m' : ''}',
                trailing: last == null
                    ? null
                    : TextButton(
                        onPressed: () => Navigator.of(context)
                            .push(MaterialPageRoute(builder: (_) => const Scaffold(body: MapScreen(standalone: true)))),
                        child: const Text('Voir'),
                      ),
              ),
              _StatusTile(
                icon: Icons.mic,
                title: ended ? 'Enregistrement audio terminé' : 'Enregistrement audio actif',
                subtitle: '${d.preuves.length} segment(s) de 30 s chiffré(s) AES-256 et horodaté(s)',
              ),
              const SectionTitle('Contacts prévenus par SMS'),
              if (smsByContact.isEmpty)
                Text(
                  Platform.isIOS
                      ? "Touchez « Envoyer » dans Messages pour prévenir vos contacts."
                      : 'Envoi en cours… (le premier SMS part dès que la position est connue, au plus tard après 15 s)',
                  style: TextStyle(color: cs.onSurfaceVariant),
                )
              else
                ...smsByContact.entries.map((e) {
                  final ok = e.value.where((n) => n.statut == 'envoyee').length;
                  final failed = e.value.where((n) => n.statut == 'echouee').length;
                  final pending = e.value.length - ok - failed;
                  return ListTile(
                    contentPadding: EdgeInsets.zero,
                    leading: CircleAvatar(child: Text(e.key.isEmpty ? '?' : e.key[0].toUpperCase())),
                    title: Text(e.key),
                    subtitle: Text([
                      if (ok > 0) '$ok SMS envoyé(s)',
                      if (pending > 0) '$pending en cours',
                      if (failed > 0) '$failed échoué(s) — vérifiez le crédit et le réseau',
                    ].join(' • ')),
                    trailing: Icon(
                      failed > 0 && ok == 0 ? Icons.error_outline : (pending > 0 ? Icons.schedule : Icons.check_circle),
                      color: failed > 0 && ok == 0 ? cs.error : (pending > 0 ? cs.outline : Colors.green),
                    ),
                  );
                }),
              if (Platform.isIOS && !ended && !startSent)
                OutlinedButton.icon(
                  icon: const Icon(Icons.sms_outlined),
                  label: const Text("Envoyer le SMS d'alerte"),
                  onPressed: () => _resendIos(d),
                ),
              const SizedBox(height: 24),
              if (!ended) ...[
                SizedBox(
                  height: 56,
                  child: FilledButton.icon(
                    style: FilledButton.styleFrom(backgroundColor: cs.error, foregroundColor: cs.onError),
                    icon: const Icon(Icons.call),
                    label: Text('Appeler les secours ($emergency)'),
                    onPressed: () => _callEmergency(emergency),
                  ),
                ),
                const SizedBox(height: 12),
                SizedBox(
                  height: 52,
                  child: OutlinedButton(
                    onPressed: _ending ? null : _end,
                    child: _ending ? const CircularProgressIndicator() : const Text("Terminer l'alerte"),
                  ),
                ),
              ] else
                FilledButton(onPressed: () => Navigator.of(context).pop(), child: const Text("Retour à l'accueil")),
            ],
          ),
        );
      },
    );
  }
}

class _StatusTile extends StatelessWidget {
  const _StatusTile({required this.icon, required this.title, required this.subtitle, this.trailing});

  final IconData icon;
  final String title, subtitle;
  final Widget? trailing;

  @override
  Widget build(BuildContext context) => Card(
        elevation: 0,
        color: Theme.of(context).colorScheme.surfaceContainerHigh,
        child: ListTile(leading: Icon(icon), title: Text(title), subtitle: Text(subtitle), trailing: trailing),
      );
}
