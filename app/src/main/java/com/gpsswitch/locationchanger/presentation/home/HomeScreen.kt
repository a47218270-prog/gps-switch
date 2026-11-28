package com.gpsswitch.locationchanger.presentation.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gpsswitch.locationchanger.R
import com.gpsswitch.locationchanger.domain.model.AppError
import com.gpsswitch.locationchanger.domain.model.Place
import com.gpsswitch.locationchanger.domain.model.SimulationState
import com.gpsswitch.locationchanger.presentation.components.ErrorBanner
import com.gpsswitch.locationchanger.presentation.components.GradientBadge
import com.gpsswitch.locationchanger.presentation.components.SectionCard
import com.gpsswitch.locationchanger.presentation.components.SectionLabel
import com.gpsswitch.locationchanger.presentation.components.StatusDot

/** The first screen: status, the chosen place, start/stop, shortcuts and recent places. */
@Composable
fun HomeScreen(
    simulation: SimulationState,
    selected: Place?,
    recents: List<Place>,
    error: AppError?,
    onDismissError: () -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onPickRecent: (Place) -> Unit,
    onOpenMap: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenFavorites: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val running = simulation as? SimulationState.Running
    val shown = running?.place ?: selected

    Column(
        Modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GradientBadge(Icons.Filled.LocationOn, size = 48)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall, color = colors.onBackground)
                Text(stringResource(R.string.app_tagline), style = MaterialTheme.typography.bodyMedium, color = colors.secondary)
            }
        }
        Spacer(Modifier.height(20.dp))

        if (error != null) {
            ErrorBanner(error, onDismissError)
            Spacer(Modifier.height(12.dp))
        }

        // Status
        SectionCard {
            Text(stringResource(R.string.home_status_title), style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusDot(active = running != null, activeColor = colors.primary, idleColor = colors.onSurfaceVariant)
                Spacer(Modifier.width(10.dp))
                Text(
                    stringResource(if (running != null) R.string.status_running else R.string.status_idle),
                    style = MaterialTheme.typography.titleMedium,
                    color = if (running != null) colors.primary else colors.onSurface
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(if (running != null) R.string.status_running_hint else R.string.status_idle_hint),
                style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(12.dp))

        // Chosen place + start/stop
        SectionCard {
            Text(stringResource(R.string.home_current_location), style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
            Spacer(Modifier.height(10.dp))
            if (shown == null) {
                Text(stringResource(R.string.home_no_location), style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
                Text(stringResource(R.string.home_no_location_hint), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Place, contentDescription = null, tint = colors.secondary)
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(shown.name.ifBlank { shown.coordinatesText }, style = MaterialTheme.typography.titleMedium, color = colors.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(shown.coordinatesText, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            if (running != null) {
                Button(
                    onClick = onStop,
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.error, contentColor = colors.onError)
                ) {
                    Icon(Icons.Filled.Stop, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.stop_simulation), style = MaterialTheme.typography.labelLarge)
                }
            } else {
                Button(
                    onClick = if (shown == null) onOpenMap else onStart,
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Icon(if (shown == null) Icons.Filled.Map else Icons.Filled.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(if (shown == null) R.string.home_action_map else R.string.home_start), style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        SectionLabel(stringResource(R.string.home_quick_actions))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuickAction(Icons.Filled.Map, stringResource(R.string.home_action_map), onOpenMap, Modifier.weight(1f))
            QuickAction(Icons.Filled.Search, stringResource(R.string.home_action_search), onOpenSearch, Modifier.weight(1f))
            QuickAction(Icons.Filled.Star, stringResource(R.string.home_action_favorites), onOpenFavorites, Modifier.weight(1f))
        }

        SectionLabel(stringResource(R.string.home_recent))
        SectionCard {
            if (recents.isEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.History, contentDescription = null, tint = colors.onSurfaceVariant)
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.home_recent_empty), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                }
            } else {
                recents.forEachIndexed { i, place ->
                    if (i > 0) HorizontalDivider(Modifier.padding(vertical = 4.dp), color = colors.outline)
                    PlaceRow(place, onClick = { onPickRecent(place) })
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun PlaceRow(place: Place, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.History, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(place.name, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(place.coordinatesText, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun QuickAction(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Card(
        onClick = onClick,
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(vertical = 16.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
            Spacer(Modifier.height(8.dp))
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center, maxLines = 2)
        }
    }
}
