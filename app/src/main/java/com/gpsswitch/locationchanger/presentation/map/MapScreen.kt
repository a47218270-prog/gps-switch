package com.gpsswitch.locationchanger.presentation.map

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EditLocationAlt
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.gpsswitch.locationchanger.R
import com.gpsswitch.locationchanger.domain.model.AppError
import com.gpsswitch.locationchanger.domain.model.CoordinateInput
import com.gpsswitch.locationchanger.domain.model.Place
import com.gpsswitch.locationchanger.domain.model.SimulationState
import com.gpsswitch.locationchanger.domain.model.parseCoordinates
import com.gpsswitch.locationchanger.presentation.components.ErrorBanner
import com.gpsswitch.locationchanger.presentation.near
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.TilesOverlay

private val Madinah = GeoPoint(24.4672, 39.6111)

/**
 * The map (OpenStreetMap). Tap (or long-press) anywhere to drop a pin; drag the pin to adjust it.
 * The star saves the pin to Favorites with a name; saved favorites show as gold pins.
 * The card at the bottom starts or stops the simulation and saves the place to Favorites.
 */
@Composable
fun MapScreen(
    darkTheme: Boolean,
    selected: Place?,
    selectedIsFavorite: Boolean,
    favorites: List<Place>,
    simulation: SimulationState,
    error: AppError?,
    online: Boolean,
    onDismissError: () -> Unit,
    onTap: (Double, Double) -> Unit,
    onEnterCoordinates: (Double, Double) -> Unit,
    onOpenSearch: () -> Unit,
    onPickFavorite: (Place) -> Unit,
    onSaveFavorite: (String) -> Unit,
    onRemoveFavorite: () -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val running = simulation as? SimulationState.Running
    var showDialog by rememberSaveable { mutableStateOf(false) }
    var showSaveDialog by rememberSaveable { mutableStateOf(false) }
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnPickFavorite by rememberUpdatedState(onPickFavorite)

    val mapView = remember { createMap(context) { lat, lng -> currentOnTap(lat, lng) } }
    // The chosen spot: a pin you can drag with your finger to adjust it.
    val marker = remember {
        Marker(mapView).apply {
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            isDraggable = true
            setOnMarkerClickListener { _, _ -> true }
            setOnMarkerDragListener(object : Marker.OnMarkerDragListener {
                override fun onMarkerDrag(m: Marker) = Unit
                override fun onMarkerDragStart(m: Marker) = Unit
                override fun onMarkerDragEnd(m: Marker) { currentOnTap(m.position.latitude, m.position.longitude) }
            })
        }
    }
    // Saved favorites, drawn as gold star pins. Tap one to choose it.
    val favoriteMarkers = remember { mutableListOf<Marker>() }

    // Pause/resume the map with the screen, and free it when leaving.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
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

    // Move the camera to the chosen place.
    val target = running?.place ?: selected
    LaunchedEffect(target?.latitude, target?.longitude) {
        if (target != null) mapView.controller.animateTo(GeoPoint(target.latitude, target.longitude), 16.0, 600L)
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView(
            factory = { mapView },
            modifier = Modifier.fillMaxSize(),
            update = { map ->
                map.overlayManager.tilesOverlay.setColorFilter(if (darkTheme) TilesOverlay.INVERT_COLORS else null)
                map.overlays.removeAll(favoriteMarkers)
                favoriteMarkers.clear()
                favorites.filter { target == null || !it.near(target) }.forEach { fav ->
                    favoriteMarkers += Marker(map).apply {
                        position = GeoPoint(fav.latitude, fav.longitude)
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                        icon = ContextCompat.getDrawable(map.context, R.drawable.ic_pin_favorite)
                        setOnMarkerClickListener { _, _ -> currentOnPickFavorite(fav); true }
                    }
                }
                map.overlays.addAll(favoriteMarkers)
                map.overlays.remove(marker)
                if (target != null) {
                    marker.position = GeoPoint(target.latitude, target.longitude)
                    marker.title = target.name
                    marker.icon = ContextCompat.getDrawable(
                        map.context,
                        when {
                            running != null -> R.drawable.ic_pin_active
                            selectedIsFavorite -> R.drawable.ic_pin_favorite
                            else -> R.drawable.ic_pin
                        }
                    )
                    marker.isDraggable = running == null
                    map.overlays.add(marker)
                }
                map.invalidate()
            }
        )

        // Top: search + coordinates
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Card(
                    onClick = onOpenSearch,
                    modifier = Modifier.weight(1f).height(52.dp),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = colors.surface)
                ) {
                    Row(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Search, contentDescription = null, tint = colors.onSurfaceVariant)
                        Spacer(Modifier.width(10.dp))
                        Text(stringResource(R.string.map_search_hint), color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Spacer(Modifier.width(8.dp))
                FilledTonalIconButton(onClick = { showDialog = true }, modifier = Modifier.size(52.dp)) {
                    Icon(Icons.Filled.EditLocationAlt, contentDescription = stringResource(R.string.map_manual_title))
                }
            }
            val shownError = error ?: if (!online) AppError.MapUnavailable else null
            if (shownError != null) {
                Spacer(Modifier.height(8.dp))
                ErrorBanner(shownError, onDismissError, Modifier)
            }
        }

        // Bottom: chosen place
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(12.dp)) {
            Text(
                "© OpenStreetMap",
                fontSize = 10.sp,
                color = Color.DarkGray,
                modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)
            )
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = colors.surface)
            ) {
                Column(Modifier.padding(16.dp)) {
                    if (target == null) {
                        Text(stringResource(R.string.map_tap_hint), style = MaterialTheme.typography.bodyLarge, color = colors.onSurface)
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Place, contentDescription = null, tint = if (running != null) colors.primary else colors.secondary)
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    target.name.ifBlank { stringResource(R.string.map_finding_name) },
                                    style = MaterialTheme.typography.titleMedium, color = colors.onSurface,
                                    maxLines = 2, overflow = TextOverflow.Ellipsis
                                )
                                Text(target.coordinatesText, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                            }
                            FilledTonalIconButton(onClick = { if (selectedIsFavorite) onRemoveFavorite() else showSaveDialog = true }, enabled = running == null || selected?.near(running.place) == true) {
                                Icon(
                                    if (selectedIsFavorite) Icons.Filled.Star else Icons.Filled.StarBorder,
                                    contentDescription = stringResource(R.string.map_save_favorite),
                                    tint = if (selectedIsFavorite) colors.primary else colors.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        if (running != null) {
                            Button(
                                onClick = onStop,
                                modifier = Modifier.fillMaxWidth().height(50.dp),
                                shape = MaterialTheme.shapes.medium,
                                colors = ButtonDefaults.buttonColors(containerColor = colors.error, contentColor = colors.onError)
                            ) {
                                Icon(Icons.Filled.Stop, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.stop_simulation))
                            }
                        } else {
                            Button(onClick = onStart, modifier = Modifier.fillMaxWidth().height(50.dp), shape = MaterialTheme.shapes.medium) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.map_simulate_here))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSaveDialog && target != null) {
        SaveFavoriteDialog(
            initialName = target.name,
            onDismiss = { showSaveDialog = false },
            onSave = { name -> showSaveDialog = false; onSaveFavorite(name) }
        )
    }

    if (showDialog) {
        CoordinatesDialog(
            onDismiss = { showDialog = false },
            onConfirm = { lat, lng -> showDialog = false; onEnterCoordinates(lat, lng) }
        )
    }
}

private fun createMap(context: Context, onTap: (Double, Double) -> Unit): MapView = MapView(context).apply {
    setTileSource(TileSourceFactory.MAPNIK)
    setMultiTouchControls(true)
    zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
    isTilesScaledToDpi = true
    minZoomLevel = 3.0
    controller.setZoom(12.0)
    controller.setCenter(Madinah)
    overlays.add(MapEventsOverlay(object : MapEventsReceiver {
        override fun singleTapConfirmedHelper(p: GeoPoint): Boolean { onTap(p.latitude, p.longitude); return true }
        override fun longPressHelper(p: GeoPoint): Boolean { onTap(p.latitude, p.longitude); return true }
    }))
}

/** Asks for a name before saving the pin to Favorites (for example "Home" or "Work"). */
@Composable
private fun SaveFavoriteDialog(initialName: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.map_save_favorite)) },
        text = {
            OutlinedTextField(
                value = name, onValueChange = { name = it },
                label = { Text(stringResource(R.string.favorite_name)) },
                placeholder = { Text(stringResource(R.string.favorite_name_hint)) },
                singleLine = true
            )
        },
        confirmButton = { TextButton(onClick = { onSave(name) }) { Text(stringResource(R.string.action_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } }
    )
}

/** Type latitude and longitude by hand. Shows a clear error for wrong values. */
@Composable
private fun CoordinatesDialog(onDismiss: () -> Unit, onConfirm: (Double, Double) -> Unit) {
    var latText by rememberSaveable { mutableStateOf("") }
    var lngText by rememberSaveable { mutableStateOf("") }
    val input = parseCoordinates(latText, lngText)
    val invalid = input as? CoordinateInput.Invalid
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.map_manual_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = latText, onValueChange = { latText = it },
                    label = { Text(stringResource(R.string.map_latitude)) },
                    placeholder = { Text("24.4672") },
                    isError = invalid?.latitudeWrong == true,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                OutlinedTextField(
                    value = lngText, onValueChange = { lngText = it },
                    label = { Text(stringResource(R.string.map_longitude)) },
                    placeholder = { Text("39.6111") },
                    isError = invalid?.longitudeWrong == true,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                if (invalid?.latitudeWrong == true) Text(stringResource(R.string.map_error_latitude), color = MaterialTheme.colorScheme.error)
                if (invalid?.longitudeWrong == true) Text(stringResource(R.string.map_error_longitude), color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton(
                onClick = { (input as? CoordinateInput.Valid)?.coordinates?.let { onConfirm(it.latitude, it.longitude) } },
                enabled = input is CoordinateInput.Valid
            ) { Text(stringResource(R.string.action_go)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } }
    )
}
