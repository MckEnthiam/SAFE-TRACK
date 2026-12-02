import 'dart:async';

import 'package:material_ui/material_ui.dart';
import 'package:geolocator/geolocator.dart';
import 'package:maplibre_gl/maplibre_gl.dart';
import 'package:permission_handler/permission_handler.dart';
import 'package:provider/provider.dart';

import '../../app_services.dart';
import '../../core/constants.dart';
import '../../core/format.dart';
import '../../data/models.dart';
import '../widgets/safetrack_map.dart';
import 'tracker_screen.dart';

const _armed = Color(0xFFFF8F00);
const _out = Color(0xFFD32F2F);
const _idle = Color(0xFF78909C);

Color trackerColor(Tracker t) => t.outOfZone ? _out : (t.arme ? _armed : _idle);
String trackerStatus(Tracker t) => t.outOfZone ? 'Hors zone' : (t.arme ? 'Surveillé' : 'Non surveillé');

/// Carte plein écran : ma position, objets suivis et leurs zones, trajet de l'alerte en cours.
class MapScreen extends StatefulWidget {
  const MapScreen({super.key, this.standalone = false});

  /// Ouverte depuis l'écran d'alerte (avec bouton retour).
  final bool standalone;

  @override
  State<MapScreen> createState() => _MapScreenState();
}

class _MapScreenState extends State<MapScreen> with WidgetsBindingObserver {
  MapLibreMapController? _map;
  Position? _me;
  bool _hasPermission = true;
  bool _centered = false;
  String? _selectedId;
  StreamSubscription<Position>? _locSub;
  List<Tracker> _trackers = [];
  List<GpsPosition> _trail = [];
  Alert? _active;
  final _subs = <StreamSubscription>[];

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    final s = context.read<AppServices>();
    _subs.add(s.trackers.watch().listen((v) => setState(() => _trackers = v)));
    _subs.add(s.alerts.watchActiveTrail().listen((v) => setState(() => _trail = v)));
    _subs.add(s.alerts.watchActive().listen((v) => setState(() => _active = v)));
    _startLocation();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed) _startLocation();
  }

  Future<void> _startLocation() async {
    final s = context.read<AppServices>();
    final has = await s.location.hasPermission();
    if (mounted) setState(() => _hasPermission = has);
    if (!has || _locSub != null) return;
    _locSub = s.location.stream().listen((p) {
      if (!mounted) return;
      setState(() => _me = p);
      _centerOnce();
    }, onError: (_) {});
  }

  Future<void> _requestPermission() async {
    final status = await Permission.locationWhenInUse.request();
    if (status.isPermanentlyDenied) await openAppSettings();
    await _startLocation();
  }

  void _centerOnce() {
    final me = _me;
    if (_centered || me == null || _map == null) return;
    _centered = true;
    _map!.moveCamera(CameraUpdate.newLatLngZoom(LatLng(me.latitude, me.longitude), 14.5));
  }

  void _animateTo(double lat, double lon) =>
      _map?.animateCamera(CameraUpdate.newLatLngZoom(LatLng(lat, lon), 15.5), duration: const Duration(milliseconds: 600));

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    _locSub?.cancel();
    for (final s in _subs) {
      s.cancel();
    }
    super.dispose();
  }

  MapData _data(Color primary) {
    final zones = <MapZone>[];
    final markers = <MapMarker>[];
    for (final t in _trackers) {
      if (t.arme && t.ancreLatitude != null && t.ancreLongitude != null && (t.rayon ?? 0) > 0) {
        zones.add(MapZone(t.ancreLatitude!, t.ancreLongitude!, t.rayon!, trackerColor(t), stroke: 2.5));
      }
    }
    final me = _me;
    if (me != null) {
      if (me.accuracy > 8) zones.add(MapZone(me.latitude, me.longitude, me.accuracy, primary, stroke: 1));
      markers.add(MapMarker('me', me.latitude, me.longitude, primary, radius: 8));
    }
    for (final t in _trackers.where((t) => t.hasPosition)) {
      markers.add(MapMarker(t.id, t.latitude!, t.longitude!, trackerColor(t),
          radius: t.id == _selectedId ? 14 : 11, innerDot: true));
    }
    return MapData(markers: markers, zones: zones, trail: [for (final p in _trail) (p.latitude, p.longitude)]);
  }

  @override
  Widget build(BuildContext context) {
    final cs = Theme.of(context).colorScheme;
    final located = _trackers.where((t) => t.hasPosition).toList();
    final selected = located.where((t) => t.id == _selectedId).firstOrNull;
    final top = MediaQuery.paddingOf(context).top;
    final alertActive = _active != null;

    return Scaffold(
      body: Stack(
        children: [
          Positioned.fill(
            child: SafeTrackMap(
              data: _data(cs.primary),
              initialLat: K.defaultMapLat,
              initialLon: K.defaultMapLon,
              onMarkerTap: (id) {
                if (id != 'me') setState(() => _selectedId = id);
              },
              onMapTap: () => setState(() => _selectedId = null),
              onReady: (c) {
                _map = c;
                _centerOnce();
              },
            ),
          ),
          // Bandeau d'état
          Positioned(
            top: top + 12,
            left: 16,
            right: 16,
            child: Material(
              elevation: 6,
              shadowColor: Colors.black38,
              borderRadius: BorderRadius.circular(28),
              color: alertActive ? cs.errorContainer : cs.surface,
              child: Padding(
                padding: const EdgeInsets.fromLTRB(8, 6, 8, 6),
                child: Row(
                  children: [
                    if (widget.standalone)
                      IconButton(icon: const Icon(Icons.arrow_back), onPressed: () => Navigator.pop(context))
                    else
                      const SizedBox(width: 8),
                    if (!alertActive && _hasPermission && _me == null)
                      const SizedBox.square(dimension: 16, child: CircularProgressIndicator(strokeWidth: 2))
                    else
                      Container(
                        width: 10,
                        height: 10,
                        decoration: BoxDecoration(
                          shape: BoxShape.circle,
                          color: alertActive ? cs.error : (_hasPermission ? cs.primary : cs.outline),
                        ),
                      ),
                    const SizedBox(width: 12),
                    Expanded(
                      child: Padding(
                        padding: const EdgeInsets.symmetric(vertical: 6),
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Text(
                              alertActive
                                  ? 'Alerte en cours'
                                  : !_hasPermission
                                      ? 'Localisation non autorisée'
                                      : _me == null
                                          ? 'Recherche de votre position…'
                                          : 'Ma position',
                              style: Theme.of(context).textTheme.titleSmall?.copyWith(fontWeight: FontWeight.w600),
                            ),
                            if (alertActive)
                              const Text('Votre position est envoyée par SMS à vos contacts')
                            else if (!_hasPermission)
                              const Text('Autorisez-la pour vous situer sur la carte')
                            else if (_me != null)
                              Text('Précision ±${_me!.accuracy.round()} m'),
                          ],
                        ),
                      ),
                    ),
                    if (!_hasPermission) TextButton(onPressed: _requestPermission, child: const Text('Autoriser')),
                  ],
                ),
              ),
            ),
          ),
          // Bas de carte
          Positioned(
            left: 0,
            right: 0,
            bottom: 12,
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                Padding(
                  padding: const EdgeInsets.symmetric(horizontal: 16),
                  child: Row(
                    crossAxisAlignment: CrossAxisAlignment.end,
                    children: [
                      Container(
                        padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 2),
                        decoration: BoxDecoration(
                            color: cs.surface.withValues(alpha: 0.75), borderRadius: BorderRadius.circular(6)),
                        child: Text(mapAttribution, style: Theme.of(context).textTheme.labelSmall),
                      ),
                      const Spacer(),
                      Column(
                        children: [
                          Material(
                            elevation: 6,
                            borderRadius: BorderRadius.circular(16),
                            color: cs.surface,
                            child: Column(
                              children: [
                                IconButton(
                                    tooltip: 'Zoom avant',
                                    icon: const Icon(Icons.add),
                                    onPressed: () => _map?.animateCamera(CameraUpdate.zoomIn())),
                                const SizedBox(width: 40, child: Divider(height: 1)),
                                IconButton(
                                    tooltip: 'Zoom arrière',
                                    icon: const Icon(Icons.remove),
                                    onPressed: () => _map?.animateCamera(CameraUpdate.zoomOut())),
                              ],
                            ),
                          ),
                          const SizedBox(height: 12),
                          FloatingActionButton.small(
                            heroTag: 'trackers',
                            tooltip: 'Trackers',
                            backgroundColor: cs.surface,
                            foregroundColor: cs.primary,
                            onPressed: () => Navigator.of(context)
                                .push(MaterialPageRoute(builder: (_) => const TrackerScreen())),
                            child: const Icon(Icons.gps_fixed),
                          ),
                          const SizedBox(height: 12),
                          FloatingActionButton(
                            heroTag: 'me',
                            tooltip: 'Ma position',
                            onPressed: () {
                              final me = _me;
                              if (me == null) {
                                _requestPermission();
                              } else {
                                setState(() => _selectedId = null);
                                _animateTo(me.latitude, me.longitude);
                              }
                            },
                            child: const Icon(Icons.my_location),
                          ),
                        ],
                      ),
                    ],
                  ),
                ),
                const SizedBox(height: 12),
                if (selected != null)
                  Padding(
                    padding: const EdgeInsets.symmetric(horizontal: 16),
                    child: Card(
                      elevation: 6,
                      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(24)),
                      child: Padding(
                        padding: const EdgeInsets.fromLTRB(16, 12, 4, 12),
                        child: Row(
                          children: [
                            CircleAvatar(radius: 7, backgroundColor: trackerColor(selected)),
                            const SizedBox(width: 12),
                            Expanded(
                              child: Column(
                                crossAxisAlignment: CrossAxisAlignment.start,
                                children: [
                                  Text(selected.nom,
                                      maxLines: 1,
                                      overflow: TextOverflow.ellipsis,
                                      style: Theme.of(context).textTheme.titleMedium?.copyWith(fontWeight: FontWeight.w600)),
                                  Text(trackerStatus(selected) +
                                      (_me != null
                                          ? ' • à ${formatDistance(distanceMeters(_me!.latitude, _me!.longitude, selected.latitude!, selected.longitude!))}'
                                          : '')),
                                  if (selected.dernierePositionLe != null)
                                    Text('Vu le ${displayDate(selected.dernierePositionLe)}',
                                        style: TextStyle(color: cs.onSurfaceVariant, fontSize: 12)),
                                ],
                              ),
                            ),
                            TextButton(
                              onPressed: () => Navigator.of(context)
                                  .push(MaterialPageRoute(builder: (_) => const TrackerScreen())),
                              child: const Text('Gérer'),
                            ),
                            IconButton(
                                tooltip: 'Fermer',
                                icon: const Icon(Icons.close),
                                onPressed: () => setState(() => _selectedId = null)),
                          ],
                        ),
                      ),
                    ),
                  )
                else if (located.isNotEmpty)
                  SizedBox(
                    height: 44,
                    child: ListView.separated(
                      scrollDirection: Axis.horizontal,
                      padding: const EdgeInsets.symmetric(horizontal: 16),
                      itemCount: located.length,
                      separatorBuilder: (_, _) => const SizedBox(width: 8),
                      itemBuilder: (_, i) {
                        final t = located[i];
                        return ActionChip(
                          elevation: 3,
                          avatar: CircleAvatar(radius: 5, backgroundColor: trackerColor(t)),
                          label: Text(t.nom),
                          onPressed: () {
                            setState(() => _selectedId = t.id);
                            _animateTo(t.latitude!, t.longitude!);
                          },
                        );
                      },
                    ),
                  ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}
