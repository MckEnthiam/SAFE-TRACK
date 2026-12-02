import 'dart:async';
import 'dart:io';
import 'dart:math' as math;

import 'package:material_ui/material_ui.dart';
import 'package:permission_handler/permission_handler.dart';
import 'package:provider/provider.dart';

import '../../app_services.dart';
import '../../core/constants.dart';
import '../../core/format.dart';
import '../../data/models.dart';
import '../../data/repositories.dart';
import '../../services/ble_service.dart';
import '../widgets/common.dart';
import 'map_screen.dart';

/// Objets suivis : zone de surveillance (GPS) ou balise Bluetooth, alerte en cas de déplacement suspect.
class TrackerScreen extends StatelessWidget {
  const TrackerScreen({super.key});

  @override
  Widget build(BuildContext context) {
    final s = context.read<AppServices>();
    return Scaffold(
      appBar: AppBar(title: const Text('Trackers')),
      floatingActionButton: FloatingActionButton.extended(
        icon: const Icon(Icons.add),
        label: const Text('Ajouter'),
        onPressed: () => _editTracker(context),
      ),
      body: StreamView<List<Tracker>>(
        create: s.trackers.watch,
        builder: (context, list, loading) {
          if (loading) return const Center(child: CircularProgressIndicator());
          final trackers = list ?? const <Tracker>[];
          if (trackers.isEmpty) {
            return EmptyState(
              icon: Icons.gps_fixed,
              title: 'Aucun objet suivi',
              text: 'Ajoutez un objet (moto, sac, voiture…) et définissez sa zone autorisée, '
                  'ou associez-lui une balise Bluetooth.',
              action: FilledButton.icon(
                  icon: const Icon(Icons.add), label: const Text('Ajouter un objet'), onPressed: () => _editTracker(context)),
            );
          }
          return ListView(
            padding: const EdgeInsets.fromLTRB(16, 8, 16, 96),
            children: [for (final t in trackers) _TrackerCard(tracker: t)],
          );
        },
      ),
    );
  }
}

class _TrackerCard extends StatelessWidget {
  const _TrackerCard({required this.tracker});
  final Tracker tracker;

  @override
  Widget build(BuildContext context) {
    final s = context.read<AppServices>();
    final t = tracker;
    final cs = Theme.of(context).colorScheme;
    return Card(
      elevation: 0,
      color: t.outOfZone ? cs.errorContainer : cs.surfaceContainerHigh,
      child: Padding(
        padding: const EdgeInsets.fromLTRB(16, 12, 8, 4),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(
              children: [
                CircleAvatar(
                  backgroundColor: trackerColor(t),
                  child: Icon(t.isBluetooth ? Icons.bluetooth : Icons.gps_fixed, color: Colors.white),
                ),
                const SizedBox(width: 12),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(t.nom, style: Theme.of(context).textTheme.titleMedium),
                      Text('Signal : ${t.typeSignal} • ${trackerStatus(t)}'),
                    ],
                  ),
                ),
                PopupMenuButton<String>(
                  onSelected: (v) async {
                    switch (v) {
                      case 'edit':
                        _editTracker(context, tracker: t);
                      case 'delete':
                        if (await confirmDialog(context,
                                title: 'Supprimer « ${t.nom} » ?',
                                message: "La surveillance de cet objet sera arrêtée. L'historique des alertes est conservé.",
                                confirm: 'Supprimer',
                                destructive: true) &&
                            context.mounted) {
                          await runGuarded(context, () => s.trackers.remove(t.id));
                        }
                    }
                  },
                  itemBuilder: (_) => const [
                    PopupMenuItem(value: 'edit', child: Text('Modifier')),
                    PopupMenuItem(value: 'delete', child: Text('Supprimer')),
                  ],
                ),
              ],
            ),
            const SizedBox(height: 8),
            if (t.adresseBle != null)
              Text('Balise : ${t.adresseBle}')
            else if (t.arme && t.rayon != null)
              Text('Rayon autorisé : ${t.rayon!.round()} m'),
            if (t.dernierePositionLe != null)
              Text('Dernière position : ${displayDate(t.dernierePositionLe)}',
                  style: TextStyle(color: cs.onSurfaceVariant, fontSize: 13)),
            Wrap(
              children: [
                if (t.arme)
                  TextButton.icon(
                    icon: const Icon(Icons.shield_outlined, size: 18),
                    label: const Text('Arrêter la surveillance'),
                    onPressed: () => runGuarded(context, () => s.trackers.disarm(t.id)),
                  )
                else
                  TextButton.icon(
                    icon: const Icon(Icons.shield, size: 18),
                    label: const Text('Surveiller'),
                    onPressed: () => _arm(context, t),
                  ),
                if (t.isBluetooth)
                  TextButton.icon(
                    icon: const Icon(Icons.bluetooth_searching, size: 18),
                    label: Text(t.adresseBle == null ? 'Associer une balise' : 'Changer de balise'),
                    onPressed: () => _associate(context, t),
                  )
                else
                  TextButton.icon(
                    icon: const Icon(Icons.edit_location_alt_outlined, size: 18),
                    label: const Text('Position'),
                    onPressed: () => _reportPosition(context, t),
                  ),
                if (t.arme)
                  TextButton.icon(
                    icon: const Icon(Icons.warning_amber, size: 18),
                    label: const Text('Simuler un vol'),
                    onPressed: () => _simulate(context, t),
                  ),
              ],
            ),
          ],
        ),
      ),
    );
  }
}

Future<void> _editTracker(BuildContext context, {Tracker? tracker}) async {
  final s = context.read<AppServices>();
  final nom = TextEditingController(text: tracker?.nom);
  var type = tracker?.typeSignal ?? 'GPS';
  await showDialog<void>(
    context: context,
    builder: (ctx) => StatefulBuilder(
      builder: (ctx, setLocal) => AlertDialog(
        title: Text(tracker == null ? 'Ajouter un objet' : 'Modifier l\'objet'),
        content: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            TextField(
              controller: nom,
              autofocus: true,
              textCapitalization: TextCapitalization.sentences,
              decoration: const InputDecoration(labelText: 'Nom', hintText: 'Ex : Moto, Sac à dos'),
            ),
            const SizedBox(height: 16),
            SegmentedButton<String>(
              segments: const [
                ButtonSegment(value: 'GPS', label: Text('GPS'), icon: Icon(Icons.gps_fixed)),
                ButtonSegment(value: 'Bluetooth', label: Text('Bluetooth'), icon: Icon(Icons.bluetooth)),
              ],
              selected: {type.toLowerCase() == 'bluetooth' ? 'Bluetooth' : 'GPS'},
              onSelectionChanged: (v) => setLocal(() => type = v.first),
            ),
          ],
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Annuler')),
          FilledButton(
            onPressed: () async {
              final ok = await runGuarded(ctx, () async {
                if (tracker == null) {
                  await s.trackers.add(nom.text, type);
                } else {
                  await s.trackers.edit(tracker.id, nom.text, type);
                }
              });
              if (ok && ctx.mounted) Navigator.pop(ctx);
            },
            child: const Text('Enregistrer'),
          ),
        ],
      ),
    ),
  );
}

Future<void> _arm(BuildContext context, Tracker t) async {
  final s = context.read<AppServices>();
  if (t.isBluetooth) {
    if (t.adresseBle == null) {
      showSnack(context, "Associez d'abord une balise Bluetooth à cet objet.", error: true);
      return;
    }
    await runGuarded(context, () => s.trackers.arm(t.id, 0, 0, 0),
        success: s.settings.guardEnabled
            ? '« ${t.nom} » est surveillé : alerte si la balise n\'est plus captée pendant 3 minutes'
            : 'Surveillance armée. Activez « Protection en arrière-plan » sur l\'accueil pour qu\'elle fonctionne.');
    return;
  }
  var rayon = K.defaultTrackerRadius;
  var useMine = !t.hasPosition;
  final go = await showDialog<bool>(
    context: context,
    builder: (ctx) => StatefulBuilder(
      builder: (ctx, setLocal) => AlertDialog(
        title: Text('Surveiller « ${t.nom} »'),
        content: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text('Rayon autorisé : ${rayon.round()} m'),
            Slider(value: rayon, min: 20, max: 2000, divisions: 99, onChanged: (v) => setLocal(() => rayon = v)),
            const Text("Vous serez averti si l'objet s'éloigne au-delà de ce rayon."),
            if (t.hasPosition)
              CheckboxListTile(
                contentPadding: EdgeInsets.zero,
                title: const Text('Centrer la zone sur ma position actuelle'),
                value: useMine,
                onChanged: (v) => setLocal(() => useMine = v ?? false),
              ),
          ],
        ),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('Annuler')),
          FilledButton(onPressed: () => Navigator.pop(ctx, true), child: const Text('Activer')),
        ],
      ),
    ),
  );
  if (go != true || !context.mounted) return;
  await runGuarded(context, () async {
    double lat, lon;
    if (!useMine && t.hasPosition) {
      lat = t.latitude!;
      lon = t.longitude!;
    } else {
      final pos = await s.location.current();
      if (pos == null) throw AppError('Position introuvable. Activez la localisation et réessayez.');
      lat = pos.latitude;
      lon = pos.longitude;
    }
    await s.trackers.arm(t.id, lat, lon, rayon);
  }, success: '« ${t.nom} » est surveillé dans un rayon de ${rayon.round()} m');
}

Future<void> _reportPosition(BuildContext context, Tracker t) async {
  final s = context.read<AppServices>();
  final lat = TextEditingController(text: t.latitude?.toStringAsFixed(6));
  final lon = TextEditingController(text: t.longitude?.toStringAsFixed(6));
  final choice = await showDialog<String>(
    context: context,
    builder: (ctx) => AlertDialog(
      title: Text('Position de « ${t.nom} »'),
      content: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          const Text('Saisissez la position reçue de votre tracker GPS, ou utilisez celle du téléphone.'),
          const SizedBox(height: 12),
          TextField(
              controller: lat,
              keyboardType: const TextInputType.numberWithOptions(decimal: true, signed: true),
              decoration: const InputDecoration(labelText: 'Latitude')),
          const SizedBox(height: 12),
          TextField(
              controller: lon,
              keyboardType: const TextInputType.numberWithOptions(decimal: true, signed: true),
              decoration: const InputDecoration(labelText: 'Longitude')),
        ],
      ),
      actions: [
        TextButton(onPressed: () => Navigator.pop(ctx, 'mine'), child: const Text('Utiliser la position du téléphone')),
        FilledButton(onPressed: () => Navigator.pop(ctx, 'manual'), child: const Text('Enregistrer')),
      ],
    ),
  );
  if (choice == null || !context.mounted) return;
  var alert = false;
  final ok = await runGuarded(context, () async {
    double la, lo;
    if (choice == 'mine') {
      final pos = await s.location.current();
      if (pos == null) throw AppError('Position introuvable. Activez la localisation et réessayez.');
      la = pos.latitude;
      lo = pos.longitude;
    } else {
      la = double.tryParse(lat.text.replaceAll(',', '.')) ?? double.nan;
      lo = double.tryParse(lon.text.replaceAll(',', '.')) ?? double.nan;
      if (la.isNaN || lo.isNaN) throw AppError('Coordonnées invalides');
    }
    alert = await s.engine.reportTrackerPosition(t, la, lo);
  });
  if (ok && context.mounted) {
    showSnack(context,
        alert ? 'Déplacement suspect détecté : alerte enregistrée et notification envoyée' : 'Position de « ${t.nom} » mise à jour');
  }
}

/// Démonstration : simule un déplacement hors zone (1,5 × le rayon) ou la perte de la balise.
Future<void> _simulate(BuildContext context, Tracker t) async {
  final s = context.read<AppServices>();
  if (t.adresseBle != null) {
    final alert = await s.engine.trackerLost(t);
    if (context.mounted) {
      showSnack(context, alert ? 'Perte du signal simulée : alerte enregistrée et notification envoyée' : 'Objet déjà signalé hors de portée');
    }
    return;
  }
  final lat = t.ancreLatitude, lon = t.ancreLongitude, r = t.rayon;
  if (lat == null || lon == null || r == null) return;
  final d = r * 1.5;
  final dLat = d / 111320.0 / math.sqrt2;
  final dLon = d / (111320.0 * math.cos(lat * math.pi / 180)) / math.sqrt2;
  var alert = false;
  await runGuarded(context, () async => alert = await s.engine.reportTrackerPosition(t, lat + dLat, lon + dLon));
  if (context.mounted) {
    showSnack(context, alert ? 'Déplacement suspect détecté : alerte enregistrée et notification envoyée' : 'Objet déjà hors zone');
  }
}

Future<void> _associate(BuildContext context, Tracker t) async {
  final s = context.read<AppServices>();
  final perms = await s.ble.permissions.request();
  if (perms.values.any((p) => p.isPermanentlyDenied)) {
    await openAppSettings();
    return;
  }
  if (!context.mounted) return;
  final address = await showModalBottomSheet<String>(
    context: context,
    isScrollControlled: true,
    showDragHandle: true,
    builder: (_) => _BleScanSheet(scanner: s.ble, tracker: t),
  );
  if (address == null || !context.mounted) return;
  await runGuarded(context, () => s.trackers.linkBluetooth(t.id, address.isEmpty ? null : address),
      success: address.isEmpty ? 'Balise dissociée' : 'Balise associée à « ${t.nom} »');
}

class _BleScanSheet extends StatefulWidget {
  const _BleScanSheet({required this.scanner, required this.tracker});
  final BleScanner scanner;
  final Tracker tracker;

  @override
  State<_BleScanSheet> createState() => _BleScanSheetState();
}

class _BleScanSheetState extends State<_BleScanSheet> {
  final _found = <String, BleDevice>{};
  StreamSubscription<BleDevice>? _sub;
  String? _status;
  bool _scanning = false;

  @override
  void initState() {
    super.initState();
    _scan();
  }

  Future<void> _scan() async {
    await _sub?.cancel();
    setState(() {
      _found.clear();
      _status = null;
      _scanning = true;
    });
    final reason = await widget.scanner.unavailableReason();
    if (!mounted) return;
    if (reason != null) {
      setState(() {
        _status = reason;
        _scanning = false;
      });
      return;
    }
    _sub = widget.scanner.scan().listen(
      (d) => setState(() => _found[d.id] = d),
      onError: (_) => setState(() {
        _status = 'Recherche interrompue. Réessayez.';
        _scanning = false;
      }),
    );
    Timer(const Duration(seconds: 20), () {
      _sub?.cancel();
      if (mounted) setState(() => _scanning = false);
    });
  }

  @override
  void dispose() {
    _sub?.cancel();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final devices = _found.values.toList()..sort((a, b) => b.rssi.compareTo(a.rssi));
    return SizedBox(
      height: MediaQuery.sizeOf(context).height * 0.7,
      child: Column(
        children: [
          Padding(
            padding: const EdgeInsets.symmetric(horizontal: 24),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text('Associer une balise à « ${widget.tracker.nom} »', style: Theme.of(context).textTheme.titleLarge),
                const SizedBox(height: 8),
                Text(Platform.isIOS
                    ? 'Approchez la balise du téléphone. Sur iPhone, la surveillance fonctionne quand SafeTrack est ouvert.'
                    : 'Approchez la balise du téléphone : elle apparaît en tête de liste (signal le plus fort).'),
                const SizedBox(height: 8),
                if (_scanning) const LinearProgressIndicator(),
                if (_status != null) Text(_status!, style: TextStyle(color: Theme.of(context).colorScheme.error)),
              ],
            ),
          ),
          Expanded(
            child: ListView(
              children: [
                for (final d in devices.take(30))
                  ListTile(
                    leading: const Icon(Icons.bluetooth),
                    title: Text(d.name),
                    subtitle: Text('${d.id} • ${d.rssi} dBm'),
                    trailing: FilledButton.tonal(onPressed: () => Navigator.pop(context, d.id), child: const Text('Associer')),
                  ),
              ],
            ),
          ),
          Padding(
            padding: const EdgeInsets.all(16),
            child: Row(
              children: [
                if (widget.tracker.adresseBle != null)
                  TextButton(onPressed: () => Navigator.pop(context, ''), child: const Text('Dissocier')),
                const Spacer(),
                OutlinedButton(onPressed: _scanning ? null : _scan, child: const Text('Rechercher à nouveau')),
              ],
            ),
          ),
        ],
      ),
    );
  }
}
