import 'dart:async';
import 'dart:io';

import 'package:audioplayers/audioplayers.dart';
import 'package:material_ui/material_ui.dart';
import 'package:maplibre_gl/maplibre_gl.dart' show CameraUpdate, LatLng, LatLngBounds;
import 'package:provider/provider.dart';
import 'package:share_plus/share_plus.dart';

import '../../app_services.dart';
import '../../core/constants.dart';
import '../../core/format.dart';
import '../../data/models.dart';
import '../widgets/common.dart';
import '../widgets/safetrack_map.dart';
import 'alert_screen.dart';

IconData _icon(String type) => switch (type) {
      K.typeChute => Icons.personal_injury_outlined,
      K.typeSecousse => Icons.vibration,
      K.typeDeplacement => Icons.gps_off,
      _ => Icons.sos,
    };

/// Historique des alertes, filtrable par type.
class HistoryScreen extends StatefulWidget {
  const HistoryScreen({super.key});

  @override
  State<HistoryScreen> createState() => _HistoryScreenState();
}

class _HistoryScreenState extends State<HistoryScreen> {
  String _filter = 'tous';

  @override
  Widget build(BuildContext context) {
    final s = context.read<AppServices>();
    final cs = Theme.of(context).colorScheme;
    const filters = {
      'tous': 'Tous',
      K.typeManuel: 'Manuel',
      K.typeChute: 'Chute',
      K.typeSecousse: 'Secousse',
      K.typeDeplacement: 'Objets',
    };
    return Scaffold(
      appBar: AppBar(title: const Text('Historique')),
      body: Column(
        children: [
          SizedBox(
            height: 52,
            child: ListView(
              scrollDirection: Axis.horizontal,
              padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 6),
              children: [
                for (final e in filters.entries)
                  Padding(
                    padding: const EdgeInsets.only(right: 8),
                    child: FilterChip(
                      label: Text(e.value),
                      selected: _filter == e.key,
                      onSelected: (_) => setState(() => _filter = e.key),
                    ),
                  ),
              ],
            ),
          ),
          Expanded(
            child: StreamView<List<Alert>>(
              create: s.alerts.watchAll,
              builder: (context, data, loading) {
                if (loading) return const Center(child: CircularProgressIndicator());
                final list = (data ?? const <Alert>[]).where((a) => _filter == 'tous' || a.type == _filter).toList();
                if (list.isEmpty) {
                  return const EmptyState(
                      icon: Icons.history, title: 'Aucune alerte', text: 'Les alertes déclenchées apparaîtront ici.');
                }
                return ListView.separated(
                  padding: const EdgeInsets.all(16),
                  itemCount: list.length,
                  separatorBuilder: (_, _) => const SizedBox(height: 8),
                  itemBuilder: (_, i) {
                    final a = list[i];
                    return Card(
                      elevation: 0,
                      color: a.isActive ? cs.errorContainer : cs.surfaceContainerHigh,
                      child: ListTile(
                        leading: CircleAvatar(
                          backgroundColor: a.isActive ? cs.error : cs.primaryContainer,
                          child: Icon(_icon(a.type), color: a.isActive ? cs.onError : cs.onPrimaryContainer),
                        ),
                        title: Text(alertTypeLabel(a.type), style: const TextStyle(fontWeight: FontWeight.w600)),
                        subtitle: Text(
                            '${a.isActive ? 'En cours' : 'Terminée'}\nDébut : ${displayDate(a.dateDebut)}${a.dateFin != null ? '\nFin : ${displayDate(a.dateFin)}' : ''}'),
                        isThreeLine: true,
                        trailing: const Icon(Icons.chevron_right),
                        onTap: () => Navigator.of(context).push(MaterialPageRoute(
                          settings: a.isActive ? const RouteSettings(name: ActiveAlertScreen.routeName) : null,
                          builder: (_) => a.isActive ? ActiveAlertScreen(alertId: a.id) : AlertDetailScreen(alertId: a.id),
                        )),
                      ),
                    );
                  },
                );
              },
            ),
          ),
        ],
      ),
    );
  }
}

/// Détail d'une alerte : parcours GPS, preuves audio (écoute), notifications, export pour les autorités.
class AlertDetailScreen extends StatefulWidget {
  const AlertDetailScreen({super.key, required this.alertId});
  final String alertId;

  @override
  State<AlertDetailScreen> createState() => _AlertDetailScreenState();
}

class _AlertDetailScreenState extends State<AlertDetailScreen> {
  final _player = AudioPlayer();
  String? _playingId;
  final _integrity = <String, bool>{};
  bool _exporting = false;

  @override
  void initState() {
    super.initState();
    _player.onPlayerComplete.listen((_) {
      if (mounted) setState(() => _playingId = null);
    });
  }

  @override
  void dispose() {
    _player.dispose();
    context.read<AppServices>().exporter.clearPlaybackCache();
    super.dispose();
  }

  Future<void> _togglePlay(Evidence e) async {
    if (_playingId == e.id) {
      await _player.stop();
      setState(() => _playingId = null);
      return;
    }
    try {
      final (file, ok) = await context.read<AppServices>().exporter.decryptForPlayback(e);
      setState(() {
        _integrity[e.id] = ok;
        _playingId = e.id;
      });
      await _player.stop();
      await _player.play(DeviceFileSource(file.path));
    } catch (_) {
      setState(() => _integrity[e.id] = false);
      if (mounted) showSnack(context, 'Lecture impossible : fichier illisible', error: true);
    }
  }

  Future<void> _export() async {
    final s = context.read<AppServices>();
    final reason = TextEditingController();
    final pwd = TextEditingController();
    final go = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('Exporter le dossier de preuves'),
        content: SingleChildScrollView(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              const Text(
                  'Le dossier contient le rapport, le trajet GPS et les enregistrements déchiffrés. Il sera consigné dans le journal d\'audit.'),
              const SizedBox(height: 12),
              TextField(
                  controller: reason,
                  decoration: const InputDecoration(labelText: 'Motif (ex : plainte au commissariat)')),
              const SizedBox(height: 12),
              PasswordField(controller: pwd),
            ],
          ),
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('Annuler')),
          FilledButton(onPressed: () => Navigator.pop(ctx, true), child: const Text('Exporter')),
        ],
      ),
    );
    if (go != true || !mounted) return;
    setState(() => _exporting = true);
    try {
      if (!await s.auth.verifyPassword(pwd.text)) {
        if (mounted) showSnack(context, 'Mot de passe incorrect', error: true);
        return;
      }
      final r = await s.exporter.exportAlert(widget.alertId, reason.text);
      if (!mounted) return;
      showSnack(context,
          r.integrityOk ? 'Dossier prêt (${r.audioCount} audio, intégrité vérifiée)' : 'Dossier prêt, mais une anomalie d\'intégrité a été détectée (voir rapport.txt)');
      await SharePlus.instance.share(ShareParams(files: [XFile(r.file.path)], subject: 'Dossier de preuves SafeTrack'));
    } catch (e) {
      if (mounted) showSnack(context, errorText(e), error: true);
    } finally {
      if (mounted) setState(() => _exporting = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final s = context.read<AppServices>();
    final cs = Theme.of(context).colorScheme;
    return Scaffold(
      appBar: AppBar(title: const Text("Détail de l'alerte")),
      body: StreamView<AlertDetail?>(
        create: () => s.alerts.watchDetail(widget.alertId),
        builder: (context, d, loading) {
          if (loading) return const Center(child: CircularProgressIndicator());
          if (d == null) return const Center(child: Text('Alerte introuvable'));
          final pts = [for (final p in d.positions) (p.latitude, p.longitude)];
          return ListView(
            padding: const EdgeInsets.all(16),
            children: [
              Card(
                elevation: 0,
                color: cs.surfaceContainerHigh,
                child: Padding(
                  padding: const EdgeInsets.all(20),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(alertTypeLabel(d.alert.type),
                          style: Theme.of(context).textTheme.headlineSmall?.copyWith(color: cs.error, fontWeight: FontWeight.bold)),
                      const SizedBox(height: 8),
                      Text('Statut : ${d.alert.isActive ? 'En cours' : 'Terminée'} • déclenchement ${d.alert.modeDeclenchement}'),
                      Text('Début : ${displayDate(d.alert.dateDebut)}'),
                      if (d.alert.dateFin != null) Text('Fin : ${displayDate(d.alert.dateFin)}'),
                    ],
                  ),
                ),
              ),
              if (pts.isNotEmpty) ...[
                SectionTitle('Parcours GPS (${pts.length} points)'),
                SizedBox(
                  height: 240,
                  child: ClipRRect(
                    borderRadius: BorderRadius.circular(16),
                    child: _TrailMap(points: pts),
                  ),
                ),
              ],
              SectionTitle('Preuves audio (${d.preuves.length})'),
              if (d.preuves.isEmpty)
                Text('Aucun enregistrement audio pour cette alerte.', style: TextStyle(color: cs.onSurfaceVariant))
              else
                for (final e in d.preuves)
                  Card(
                    elevation: 0,
                    color: cs.surfaceContainerHigh,
                    child: ListTile(
                      title: Text('Enregistrement du ${displayDate(e.creeLe)}'),
                      subtitle: Row(
                        children: [
                          Icon(Icons.lock, size: 14, color: cs.primary),
                          const SizedBox(width: 4),
                          Expanded(
                            child: Text(
                              switch (_integrity[e.id]) {
                                true => '${e.algorithme} • intégrité vérifiée',
                                false => '${e.algorithme} • INTÉGRITÉ NON CONFIRMÉE',
                                null => '${e.algorithme} • SHA-256 ${e.hashIntegrite.substring(0, 12)}…',
                              },
                              overflow: TextOverflow.ellipsis,
                              style: TextStyle(color: _integrity[e.id] == false ? cs.error : cs.primary, fontSize: 13),
                            ),
                          ),
                        ],
                      ),
                      trailing: IconButton(
                        tooltip: _playingId == e.id ? 'Arrêter' : 'Écouter',
                        icon: Icon(_playingId == e.id ? Icons.stop : Icons.play_arrow),
                        onPressed: () => _togglePlay(e),
                      ),
                    ),
                  ),
              const SizedBox(height: 8),
              OutlinedButton.icon(
                icon: _exporting
                    ? const SizedBox.square(dimension: 18, child: CircularProgressIndicator(strokeWidth: 2))
                    : const Icon(Icons.ios_share),
                label: const Text('Exporter le dossier de preuves'),
                onPressed: _exporting ? null : _export,
              ),
              SectionTitle('Notifications (${d.notifications.length})'),
              for (final n in d.notifications)
                ListTile(
                  contentPadding: EdgeInsets.zero,
                  leading: Icon(n.canal == 'sms' ? Icons.sms_outlined : Icons.notifications_none),
                  title: Text(n.contactNom),
                  subtitle: Text('${_notifType(n.type)} • ${n.canal.toUpperCase()} • ${displayDate(n.envoyeeLe)}'),
                  trailing: Text(
                    switch (n.statut) { 'envoyee' => 'Envoyée', 'echouee' => 'Échouée', _ => 'En cours' },
                    style: TextStyle(color: n.statut == 'echouee' ? cs.error : null),
                  ),
                ),
            ],
          );
        },
      ),
    );
  }

  String _notifType(String t) => switch (t) {
        'debut' => "Début d'alerte",
        'position' => 'Position',
        'fin' => "Fin d'alerte",
        'tracker' => 'Objet suivi',
        _ => t,
      };
}

class _TrailMap extends StatefulWidget {
  const _TrailMap({required this.points});
  final List<(double, double)> points;

  @override
  State<_TrailMap> createState() => _TrailMapState();
}

class _TrailMapState extends State<_TrailMap> {
  @override
  Widget build(BuildContext context) {
    final pts = widget.points;
    final first = pts.first, last = pts.last;
    return SafeTrackMap(
      initialLat: last.$1,
      initialLon: last.$2,
      initialZoom: 15,
      data: MapData(
        trail: pts,
        markers: [
          MapMarker('depart', first.$1, first.$2, const Color(0xFF2E7D32), radius: 10, innerDot: true),
          if (pts.length > 1) MapMarker('fin', last.$1, last.$2, const Color(0xFFD32F2F), radius: 10, innerDot: true),
        ],
      ),
      onReady: (c) async {
        if (pts.length < 2) return;
        var minLat = pts.first.$1, maxLat = minLat, minLon = pts.first.$2, maxLon = minLon;
        for (final p in pts) {
          if (p.$1 < minLat) minLat = p.$1;
          if (p.$1 > maxLat) maxLat = p.$1;
          if (p.$2 < minLon) minLon = p.$2;
          if (p.$2 > maxLon) maxLon = p.$2;
        }
        if (maxLat - minLat < 1e-5 && maxLon - minLon < 1e-5) return;
        await c.moveCamera(CameraUpdate.newLatLngBounds(
          LatLngBounds(southwest: LatLng(minLat, minLon), northeast: LatLng(maxLat, maxLon)),
          left: 40,
          top: 40,
          right: 40,
          bottom: 40,
        ));
      },
    );
  }
}

/// Fichier partagé par l'export de données (Profil).
Future<void> shareFile(File f, String subject) =>
    SharePlus.instance.share(ShareParams(files: [XFile(f.path)], subject: subject));
