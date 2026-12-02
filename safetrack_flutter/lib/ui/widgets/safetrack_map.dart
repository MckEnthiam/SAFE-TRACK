import 'dart:math' as math;

import 'package:material_ui/material_ui.dart';
import 'package:maplibre_gl/maplibre_gl.dart';

/// Pastille ronde sur la carte (position, objet suivi, départ…).
class MapMarker {
  final String id;
  final double lat, lon;
  final Color color;
  final double radius;

  /// Point blanc central : distingue les objets de la position de l'utilisateur.
  final bool innerDot;
  const MapMarker(this.id, this.lat, this.lon, this.color, {this.radius = 9, this.innerDot = false});
}

/// Disque (zone de surveillance, halo de précision) de rayon exprimé en mètres.
class MapZone {
  final double lat, lon, radiusMeters;
  final Color color;
  final double stroke;
  const MapZone(this.lat, this.lon, this.radiusMeters, this.color, {this.stroke = 2});
}

class MapData {
  final List<MapMarker> markers;
  final List<MapZone> zones;

  /// Trajet (latitude, longitude) tracé en rouge.
  final List<(double, double)> trail;
  const MapData({this.markers = const [], this.zones = const [], this.trail = const []});
}

const mapAttribution = '© OpenStreetMap • OpenFreeMap';
const _styleLight = 'https://tiles.openfreemap.org/styles/liberty';
const _styleDark = 'https://tiles.openfreemap.org/styles/dark';

String _hex(Color c) => '#${(c.toARGB32() & 0xFFFFFF).toRadixString(16).padLeft(6, '0')}';

/// Carte vectorielle OpenStreetMap (fonds OpenFreeMap, sans clé d'API), claire ou sombre selon le thème.
/// Les zones déjà consultées restent disponibles hors connexion (cache).
class SafeTrackMap extends StatefulWidget {
  const SafeTrackMap({
    super.key,
    required this.data,
    required this.initialLat,
    required this.initialLon,
    this.initialZoom = 12,
    this.onMarkerTap,
    this.onMapTap,
    this.onReady,
    this.interactive = true,
  });

  final MapData data;
  final double initialLat, initialLon, initialZoom;
  final ValueChanged<String>? onMarkerTap;
  final VoidCallback? onMapTap;
  final ValueChanged<MapLibreMapController>? onReady;
  final bool interactive;

  @override
  State<SafeTrackMap> createState() => _SafeTrackMapState();
}

class _SafeTrackMapState extends State<SafeTrackMap> {
  MapLibreMapController? _controller;
  bool _styleReady = false;

  Future<void> _onStyleLoaded() async {
    final c = _controller;
    if (c == null) return;
    _styleReady = false;
    try {
      const empty = {'type': 'FeatureCollection', 'features': <Object>[]};
      await c.addGeoJsonSource('st-zones', empty);
      await c.addGeoJsonSource('st-trail', empty);
      await c.addGeoJsonSource('st-markers', empty);
      final color = ['get', 'color'];
      await c.addFillLayer('st-zones', 'st-zones-fill', FillLayerProperties(fillColor: color, fillOpacity: 0.16),
          enableInteraction: false);
      await c.addLineLayer('st-zones', 'st-zones-line',
          LineLayerProperties(lineColor: color, lineWidth: ['get', 'stroke'], lineOpacity: 0.9), enableInteraction: false);
      // Trajet : trait rouge arrondi sur liseré blanc
      await c.addLineLayer('st-trail', 'st-trail-casing',
          const LineLayerProperties(lineColor: '#FFFFFF', lineWidth: 8, lineCap: 'round', lineJoin: 'round'),
          enableInteraction: false);
      await c.addLineLayer('st-trail', 'st-trail-line',
          const LineLayerProperties(lineColor: '#E53935', lineWidth: 4.5, lineCap: 'round', lineJoin: 'round'),
          enableInteraction: false);
      // Pastilles : ombre douce, anneau blanc, cœur coloré
      await c.addCircleLayer(
          'st-markers',
          'st-markers-shadow',
          const CircleLayerProperties(
            circleRadius: ['+', ['get', 'radius'], 5],
            circleColor: '#000000',
            circleOpacity: 0.22,
            circleBlur: 0.7,
            circleTranslate: [0, 1.5],
          ),
          enableInteraction: false);
      await c.addCircleLayer(
          'st-markers',
          'st-markers-layer',
          CircleLayerProperties(
            circleRadius: const ['get', 'radius'],
            circleColor: color,
            circleStrokeColor: '#FFFFFF',
            circleStrokeWidth: 3,
          ),
          enableInteraction: false);
      await c.addCircleLayer(
          'st-markers',
          'st-markers-inner',
          const CircleLayerProperties(circleRadius: ['*', ['get', 'radius'], 0.36], circleColor: '#FFFFFF'),
          filter: ['==', ['get', 'inner'], true],
          enableInteraction: false);
      _styleReady = true;
      await _render();
      widget.onReady?.call(c);
    } catch (_) {
      // Style rechargé pendant l'ajout (changement de thème) : il sera reconstruit au prochain chargement.
    }
  }

  @override
  void didUpdateWidget(SafeTrackMap old) {
    super.didUpdateWidget(old);
    if (old.data != widget.data) _render();
  }

  Map<String, Object> _collection(List<Map<String, Object?>> features) =>
      {'type': 'FeatureCollection', 'features': features};

  List<List<double>> _circle(MapZone z) {
    const steps = 64;
    final latR = z.radiusMeters / 111320.0;
    final lonR = z.radiusMeters / (111320.0 * math.max(0.01, math.cos(z.lat * math.pi / 180)));
    return [
      for (var i = 0; i <= steps; i++)
        [z.lon + lonR * math.cos(2 * math.pi * i / steps), z.lat + latR * math.sin(2 * math.pi * i / steps)]
    ];
  }

  Future<void> _render() async {
    final c = _controller;
    if (c == null || !_styleReady) return;
    final d = widget.data;
    try {
      await c.setGeoJsonSource(
          'st-zones',
          _collection([
            for (final z in d.zones.where((z) => z.radiusMeters > 0))
              {
                'type': 'Feature',
                'properties': {'color': _hex(z.color), 'stroke': z.stroke},
                'geometry': {
                  'type': 'Polygon',
                  'coordinates': [_circle(z)]
                },
              }
          ]));
      await c.setGeoJsonSource(
          'st-trail',
          _collection([
            if (d.trail.length > 1)
              {
                'type': 'Feature',
                'properties': <String, Object>{},
                'geometry': {
                  'type': 'LineString',
                  'coordinates': [
                    for (final p in d.trail) [p.$2, p.$1]
                  ]
                },
              }
          ]));
      await c.setGeoJsonSource(
          'st-markers',
          _collection([
            for (final m in d.markers)
              {
                'type': 'Feature',
                'properties': {'id': m.id, 'color': _hex(m.color), 'radius': m.radius, 'inner': m.innerDot},
                'geometry': {
                  'type': 'Point',
                  'coordinates': [m.lon, m.lat]
                },
              }
          ]));
    } catch (_) {}
  }

  Future<void> _onClick(math.Point<double> point, LatLng _) async {
    final c = _controller;
    if (c == null) return;
    String? id;
    try {
      final features = await c.queryRenderedFeatures(point, ['st-markers-layer'], null);
      if (features.isNotEmpty) {
        final f = features.first;
        if (f is Map) id = (f['properties'] as Map?)?['id']?.toString();
      }
    } catch (_) {}
    if (id != null) {
      widget.onMarkerTap?.call(id);
    } else {
      widget.onMapTap?.call();
    }
  }

  @override
  Widget build(BuildContext context) {
    final dark = Theme.of(context).brightness == Brightness.dark;
    return MapLibreMap(
      styleString: dark ? _styleDark : _styleLight,
      initialCameraPosition: CameraPosition(target: LatLng(widget.initialLat, widget.initialLon), zoom: widget.initialZoom),
      onMapCreated: (c) => _controller = c,
      onStyleLoadedCallback: _onStyleLoaded,
      onMapClick: _onClick,
      compassEnabled: false,
      tiltGesturesEnabled: false,
      rotateGesturesEnabled: widget.interactive,
      scrollGesturesEnabled: widget.interactive,
      zoomGesturesEnabled: widget.interactive,
      logoEnabled: false,
      attributionButtonPosition: AttributionButtonPosition.bottomLeft,
      attributionButtonMargins: const math.Point(-100, -100),
      minMaxZoomPreference: const MinMaxZoomPreference(2, 19),
    );
  }
}
