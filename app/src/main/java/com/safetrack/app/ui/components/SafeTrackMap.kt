package com.safetrack.app.ui.components

import android.graphics.RectF
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import org.maplibre.geojson.Polygon
import kotlin.math.cos
import kotlin.math.sin

/** Pastille ronde affichée sur la carte (position, objet suivi, départ…). */
data class MapMarker(
    val id: String,
    val latitude: Double,
    val longitude: Double,
    val color: Int,
    val radiusDp: Float = 9f,
    /** Point blanc central : distingue les objets de la position de l'utilisateur. */
    val innerDot: Boolean = false
)

/** Disque (zone de surveillance, halo de précision) de rayon exprimé en mètres. */
data class MapZone(
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Double,
    val color: Int,
    val strokeDp: Float = 2f
)

data class MapContent(
    val markers: List<MapMarker> = emptyList(),
    val zones: List<MapZone> = emptyList(),
    /** Trajet (latitude, longitude) tracé en rouge. */
    val trail: List<Pair<Double, Double>> = emptyList()
)

/** Commandes de caméra utilisables depuis l'écran (recentrage, zoom, cadrage d'un trajet). */
class SafeTrackMapController {
    internal var map: MapLibreMap? = null

    fun animateTo(latitude: Double, longitude: Double, zoom: Double? = null) {
        val m = map ?: return
        val target = LatLng(latitude, longitude)
        val update = if (zoom != null) CameraUpdateFactory.newLatLngZoom(target, zoom) else CameraUpdateFactory.newLatLng(target)
        try { m.animateCamera(update, 600) } catch (_: Exception) {}
    }

    fun moveTo(latitude: Double, longitude: Double, zoom: Double) {
        try { map?.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(latitude, longitude), zoom)) } catch (_: Exception) {}
    }

    fun zoomBy(delta: Double) {
        try { map?.animateCamera(CameraUpdateFactory.zoomBy(delta), 250) } catch (_: Exception) {}
    }

    /** Cadre la carte sur l'ensemble des points. */
    fun fit(points: List<Pair<Double, Double>>, paddingPx: Int) {
        val m = map ?: return
        if (points.isEmpty()) return
        try {
            if (points.size == 1 || points.all { it == points.first() }) {
                m.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(points.first().first, points.first().second), 15.5))
            } else {
                val bounds = LatLngBounds.Builder().apply { points.forEach { include(LatLng(it.first, it.second)) } }.build()
                m.moveCamera(CameraUpdateFactory.newLatLngBounds(bounds, paddingPx))
            }
        } catch (_: Exception) {}
    }
}

private const val STYLE_LIGHT = "https://tiles.openfreemap.org/styles/liberty"
private const val STYLE_DARK = "https://tiles.openfreemap.org/styles/dark"

private const val SRC_ZONES = "st-zones"
private const val SRC_TRAIL = "st-trail"
private const val SRC_MARKERS = "st-markers"
private const val LAYER_MARKERS = "st-markers-layer"

const val MAP_ATTRIBUTION = "© OpenStreetMap • OpenFreeMap"

private fun hex(color: Int): String = String.format("#%06X", color and 0xFFFFFF)

private fun circlePolygon(zone: MapZone): Polygon {
    val steps = 64
    val latRadius = zone.radiusMeters / 111_320.0
    val lonRadius = zone.radiusMeters / (111_320.0 * cos(Math.toRadians(zone.latitude)).coerceAtLeast(0.01))
    val ring = (0..steps).map { i ->
        val a = 2 * Math.PI * i / steps
        Point.fromLngLat(zone.longitude + lonRadius * cos(a), zone.latitude + latRadius * sin(a))
    }
    return Polygon.fromLngLats(listOf(ring))
}

private fun installLayers(style: Style) {
    style.addSource(GeoJsonSource(SRC_ZONES))
    style.addSource(GeoJsonSource(SRC_TRAIL))
    style.addSource(GeoJsonSource(SRC_MARKERS))

    val color = Expression.toColor(Expression.get("color"))

    style.addLayer(
        FillLayer("st-zones-fill", SRC_ZONES).withProperties(
            PropertyFactory.fillColor(color),
            PropertyFactory.fillOpacity(0.16f)
        )
    )
    style.addLayer(
        LineLayer("st-zones-line", SRC_ZONES).withProperties(
            PropertyFactory.lineColor(color),
            PropertyFactory.lineWidth(Expression.get("stroke")),
            PropertyFactory.lineOpacity(0.9f)
        )
    )
    // Trajet : trait rouge arrondi sur liseré blanc
    style.addLayer(
        LineLayer("st-trail-casing", SRC_TRAIL).withProperties(
            PropertyFactory.lineColor("#FFFFFF"),
            PropertyFactory.lineWidth(8f),
            PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
            PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
        )
    )
    style.addLayer(
        LineLayer("st-trail-line", SRC_TRAIL).withProperties(
            PropertyFactory.lineColor("#E53935"),
            PropertyFactory.lineWidth(4.5f),
            PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
            PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)
        )
    )
    // Pastilles : ombre douce, anneau blanc, cœur coloré
    style.addLayer(
        CircleLayer("st-markers-shadow", SRC_MARKERS).withProperties(
            PropertyFactory.circleRadius(Expression.sum(Expression.get("radius"), Expression.literal(5))),
            PropertyFactory.circleColor("#000000"),
            PropertyFactory.circleOpacity(0.22f),
            PropertyFactory.circleBlur(0.7f),
            PropertyFactory.circleTranslate(arrayOf(0f, 1.5f))
        )
    )
    style.addLayer(
        CircleLayer(LAYER_MARKERS, SRC_MARKERS).withProperties(
            PropertyFactory.circleRadius(Expression.get("radius")),
            PropertyFactory.circleColor(color),
            PropertyFactory.circleStrokeColor("#FFFFFF"),
            PropertyFactory.circleStrokeWidth(3f)
        )
    )
    style.addLayer(
        CircleLayer("st-markers-inner", SRC_MARKERS).withProperties(
            PropertyFactory.circleRadius(Expression.product(Expression.get("radius"), Expression.literal(0.36))),
            PropertyFactory.circleColor("#FFFFFF")
        ).withFilter(Expression.eq(Expression.get("inner"), Expression.literal(true)))
    )
}

private fun render(style: Style, content: MapContent) {
    if (!style.isFullyLoaded) return
    style.getSourceAs<GeoJsonSource>(SRC_ZONES)?.setGeoJson(
        FeatureCollection.fromFeatures(content.zones.filter { it.radiusMeters > 0 }.map { zone ->
            Feature.fromGeometry(circlePolygon(zone)).apply {
                addStringProperty("color", hex(zone.color))
                addNumberProperty("stroke", zone.strokeDp)
            }
        })
    )
    style.getSourceAs<GeoJsonSource>(SRC_TRAIL)?.setGeoJson(
        FeatureCollection.fromFeatures(
            if (content.trail.size > 1) {
                listOf(Feature.fromGeometry(LineString.fromLngLats(content.trail.map { Point.fromLngLat(it.second, it.first) })))
            } else emptyList()
        )
    )
    style.getSourceAs<GeoJsonSource>(SRC_MARKERS)?.setGeoJson(
        FeatureCollection.fromFeatures(content.markers.map { marker ->
            Feature.fromGeometry(Point.fromLngLat(marker.longitude, marker.latitude)).apply {
                addStringProperty("id", marker.id)
                addStringProperty("color", hex(marker.color))
                addNumberProperty("radius", marker.radiusDp)
                addBooleanProperty("inner", marker.innerDot)
            }
        })
    )
}

/**
 * Carte de SafeTrack : fond vectoriel OpenStreetMap (OpenFreeMap, sans clé d'API), clair ou sombre
 * selon le thème. Les zones déjà consultées restent disponibles hors connexion (cache).
 */
@Composable
fun SafeTrackMap(
    content: MapContent,
    modifier: Modifier = Modifier,
    controller: SafeTrackMapController = remember { SafeTrackMapController() },
    initialLatitude: Double,
    initialLongitude: Double,
    initialZoom: Double = 11.0,
    onMarkerClick: (String) -> Unit = {},
    onMapClick: () -> Unit = {},
    /** Appelé une fois le fond de carte chargé : la caméra peut alors être cadrée. */
    onReady: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val styleUrl = if (isSystemInDarkTheme()) STYLE_DARK else STYLE_LIGHT
    val currentMarkerClick by rememberUpdatedState(onMarkerClick)
    val currentMapClick by rememberUpdatedState(onMapClick)
    val currentReady by rememberUpdatedState(onReady)

    val mapView = remember {
        MapLibre.getInstance(context.applicationContext)
        // Rendu en « texture » : la carte se comporte comme une vue ordinaire
        // (transitions entre écrans, cartes arrondies, superposition d'éléments Compose).
        MapView(context, MapLibreMapOptions.createFromAttributes(context).textureMode(true)).apply { onCreate(null) }
    }
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }

    DisposableEffect(lifecycle, mapView) {
        var started = false
        var resumed = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> { mapView.onStart(); started = true }
                Lifecycle.Event.ON_RESUME -> { mapView.onResume(); resumed = true }
                Lifecycle.Event.ON_PAUSE -> { mapView.onPause(); resumed = false }
                Lifecycle.Event.ON_STOP -> { mapView.onStop(); started = false }
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            controller.map = null
            if (resumed) mapView.onPause()
            if (started) mapView.onStop()
            mapView.onDestroy()
        }
    }

    LaunchedEffect(mapView) {
        mapView.getMapAsync { m ->
            m.uiSettings.isLogoEnabled = false
            m.uiSettings.isAttributionEnabled = false
            m.uiSettings.isCompassEnabled = false
            m.uiSettings.isTiltGesturesEnabled = false
            m.setMaxZoomPreference(19.0)
            m.cameraPosition = CameraPosition.Builder()
                .target(LatLng(initialLatitude, initialLongitude))
                .zoom(initialZoom)
                .build()
            m.addOnMapClickListener { point ->
                val p = m.projection.toScreenLocation(point)
                val r = 18f * context.resources.displayMetrics.density
                val hit = try {
                    m.queryRenderedFeatures(RectF(p.x - r, p.y - r, p.x + r, p.y + r), LAYER_MARKERS).firstOrNull()
                } catch (_: Exception) {
                    null
                }
                val id = hit?.getStringProperty("id")
                if (id != null) currentMarkerClick(id) else currentMapClick()
                id != null
            }
            controller.map = m
            map = m
        }
    }

    // (Re)charge le fond de carte quand le thème change
    LaunchedEffect(map, styleUrl) {
        val m = map ?: return@LaunchedEffect
        style = null
        m.setStyle(Style.Builder().fromUri(styleUrl)) { loaded ->
            installLayers(loaded)
            style = loaded
            currentReady()
        }
    }

    LaunchedEffect(style, content) {
        style?.let { render(it, content) }
    }

    AndroidView(factory = { mapView }, modifier = modifier)
}
