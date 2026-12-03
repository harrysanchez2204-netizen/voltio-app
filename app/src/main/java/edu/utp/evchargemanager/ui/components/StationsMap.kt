package edu.utp.evchargemanager.ui.components

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import edu.utp.evchargemanager.data.model.Station
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import java.io.File

/**
 * Mapa de estaciones con OpenStreetMap (osmdroid, sin clave de API).
 * Verde = estación aliada (reservable); gris = estación de la comunidad.
 * Tocar un marcador muestra la tarjeta de la estación abajo.
 */
@Composable
fun StationsMap(
    stations: List<Station>,
    favoriteIds: List<Int>,
    onStationClick: (Int) -> Unit,
    onToggleFavorite: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val partnerColor = MaterialTheme.colorScheme.primary.toArgb()
    val communityColor = MaterialTheme.colorScheme.outline.toArgb()
    var selectedId by rememberSaveable { mutableStateOf<Int?>(null) }
    val located = stations.filter { it.hasLocation }

    val mapView = remember {
        configureOsmdroid(context)
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            zoomController.setVisibility(org.osmdroid.views.CustomZoomButtonsController.Visibility.NEVER)
            controller.setZoom(12.5)
            controller.setCenter(GeoPoint(4.8133, -75.6961)) // Pereira
        }
    }

    // El mapa sigue el ciclo de vida de la pantalla (pausa la descarga de mosaicos en segundo plano).
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            mapView.onDetach()
        }
    }

    // clipToBounds: la vista de osmdroid dibuja fuera de su área si no se recorta (tapaba los filtros).
    Box(modifier = modifier.fillMaxSize().clipToBounds()) {
        AndroidView(
            factory = { mapView },
            modifier = Modifier.fillMaxSize().clipToBounds(),
            update = { map ->
                map.overlays.clear()
                located.forEach { station ->
                    map.overlays.add(Marker(map).apply {
                        position = GeoPoint(station.latitude!!, station.longitude!!)
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                        title = station.name
                        icon = ContextCompat.getDrawable(context, org.osmdroid.library.R.drawable.marker_default)
                            ?.mutate()?.apply { setTint(if (station.isPartner) partnerColor else communityColor) }
                        setOnMarkerClickListener { _, _ ->
                            selectedId = station.id
                            true
                        }
                    })
                }
                map.invalidate()
                // La primera vez se encuadran todas las estaciones visibles.
                if (map.tag == null && located.size > 1) {
                    map.tag = "framed"
                    val box = BoundingBox.fromGeoPoints(located.map { GeoPoint(it.latitude!!, it.longitude!!) })
                    map.post { map.zoomToBoundingBox(box.increaseByScale(1.3f), false) }
                }
            }
        )

        if (located.isEmpty()) {
            Text(
                "Ninguna estación de esta búsqueda tiene ubicación registrada.",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.align(Alignment.Center).padding(24.dp)
            )
        }

        Text(
            "© OpenStreetMap",
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)
        )

        located.firstOrNull { it.id == selectedId }?.let { station ->
            StationCard(
                station = station,
                isFavorite = station.id in favoriteIds,
                onClick = { onStationClick(station.id) },
                onToggleFavorite = { onToggleFavorite(station.id) },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, bottom = 88.dp)
            )
        }
    }
}

/** osmdroid exige un user agent propio y una carpeta de caché; se usa la caché privada de la app. */
private fun configureOsmdroid(context: Context) {
    Configuration.getInstance().apply {
        load(context, context.getSharedPreferences("osmdroid", Context.MODE_PRIVATE))
        userAgentValue = context.packageName
        osmdroidBasePath = File(context.cacheDir, "osmdroid")
        osmdroidTileCache = File(osmdroidBasePath, "tiles")
    }
}
