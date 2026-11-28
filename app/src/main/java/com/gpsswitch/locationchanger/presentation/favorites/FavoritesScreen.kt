package com.gpsswitch.locationchanger.presentation.favorites

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gpsswitch.locationchanger.R
import com.gpsswitch.locationchanger.domain.model.Place
import com.gpsswitch.locationchanger.domain.model.SimulationState
import com.gpsswitch.locationchanger.presentation.components.EmptyState
import com.gpsswitch.locationchanger.presentation.components.ScreenTitle
import com.gpsswitch.locationchanger.presentation.near

/** Saved places: tap to view on the map, ▶ to simulate straight away, 🗑 to remove. */
@Composable
fun FavoritesScreen(
    favorites: List<Place>,
    simulation: SimulationState,
    onOpen: (Place) -> Unit,
    onStart: (Place) -> Unit,
    onStop: () -> Unit,
    onRemove: (Place) -> Unit,
    onOpenMap: () -> Unit
) {
    val running = (simulation as? SimulationState.Running)?.place
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 16.dp)) {
        ScreenTitle(stringResource(R.string.nav_favorites))
        if (favorites.isEmpty()) {
            EmptyState(
                icon = Icons.Filled.Star,
                title = stringResource(R.string.favorites_empty_title),
                body = stringResource(R.string.favorites_empty_body)
            ) {
                Button(onClick = onOpenMap, shape = MaterialTheme.shapes.medium) {
                    Icon(Icons.Filled.Map, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.favorites_go_to_map))
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
                items(favorites, key = { it.id }) { place ->
                    val isRunning = running?.near(place) == true
                    FavoriteRow(place, isRunning, { onOpen(place) }, { if (isRunning) onStop() else onStart(place) }, { onRemove(place) })
                }
            }
        }
    }
}

@Composable
private fun FavoriteRow(place: Place, running: Boolean, onOpen: () -> Unit, onPlay: () -> Unit, onRemove: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Card(
        onClick = onOpen,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = colors.surfaceVariant)
    ) {
        Row(Modifier.padding(start = 16.dp, top = 10.dp, bottom = 10.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Star, contentDescription = null, tint = colors.primary)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(place.name, style = MaterialTheme.typography.bodyLarge, color = colors.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(place.coordinatesText, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
            FilledIconButton(
                onClick = onPlay,
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = if (running) colors.error else colors.primary)
            ) {
                Icon(if (running) Icons.Filled.Stop else Icons.Filled.PlayArrow, contentDescription = stringResource(if (running) R.string.stop_simulation else R.string.home_start))
            }
            IconButton(onClick = onRemove) {
                Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.action_delete), tint = colors.onSurfaceVariant)
            }
        }
    }
}
