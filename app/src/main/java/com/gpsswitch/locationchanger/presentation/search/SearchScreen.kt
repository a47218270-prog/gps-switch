package com.gpsswitch.locationchanger.presentation.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationCity
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gpsswitch.locationchanger.R
import com.gpsswitch.locationchanger.domain.model.AppError
import com.gpsswitch.locationchanger.domain.model.ArabCountries
import com.gpsswitch.locationchanger.domain.model.Country
import com.gpsswitch.locationchanger.domain.model.Place
import com.gpsswitch.locationchanger.presentation.SearchUiState
import com.gpsswitch.locationchanger.presentation.components.ErrorBanner
import com.gpsswitch.locationchanger.presentation.components.SectionLabel

/**
 * Search: pick one of the 22 Arab countries, then type a city or neighborhood
 * (for example "قباء" for the Quba neighborhood in Madinah). Results come from OpenStreetMap.
 */
@Composable
fun SearchScreen(
    arabic: Boolean,
    country: Country,
    state: SearchUiState,
    error: AppError?,
    onDismissError: () -> Unit,
    onBack: () -> Unit,
    onCountry: (Country) -> Unit,
    onQuery: (String) -> Unit,
    onSubmit: () -> Unit,
    onPick: (Place) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val chipsState = rememberLazyListState()
    LaunchedEffect(Unit) {
        val i = ArabCountries.indexOf(country)
        if (i > 0) chipsState.scrollToItem(i)
    }

    Column(Modifier.fillMaxSize().padding(top = 8.dp)) {
        Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back), tint = colors.onBackground)
            }
            OutlinedTextField(
                value = state.query,
                onValueChange = onQuery,
                modifier = Modifier.weight(1f).padding(end = 12.dp),
                placeholder = { Text(stringResource(R.string.search_hint, country.name(arabic))) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (state.query.isNotEmpty()) {
                        IconButton(onClick = { onQuery("") }) { Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_close)) }
                    }
                },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSubmit() })
            )
        }

        // Countries
        LazyRow(
            state = chipsState,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(ArabCountries, key = { it.code }) { c ->
                FilterChip(
                    selected = c.code == country.code,
                    onClick = { onCountry(c) },
                    label = { Text("${c.flag}  ${c.name(arabic)}") }
                )
            }
        }

        if (error != null) {
            ErrorBanner(error, onDismissError, Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        }

        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            if (state.query.isBlank()) {
                item { SectionLabel(stringResource(R.string.search_cities_in, country.name(arabic))) }
                items(country.cities, key = { it.nameEn }) { city ->
                    ResultRow(Icons.Filled.LocationCity, city.name(arabic), "\u2066%.4f, %.4f\u2069".format(java.util.Locale.US, city.latitude, city.longitude)) {
                        onPick(city.toPlace(arabic))
                    }
                }
                item {
                    Text(
                        stringResource(R.string.search_neighborhood_tip),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.padding(top = 12.dp)
                    )
                }
            } else if (state.loading) {
                item {
                    Row(Modifier.fillMaxWidth().padding(24.dp), horizontalArrangement = Arrangement.Center) {
                        CircularProgressIndicator(Modifier.size(32.dp))
                    }
                }
            } else if (state.searched && state.results.isEmpty()) {
                item {
                    Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.err_no_results_title), style = MaterialTheme.typography.titleMedium, color = colors.onBackground)
                        Spacer(Modifier.height(4.dp))
                        Text(stringResource(R.string.err_no_results_body), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                    }
                }
            } else {
                items(state.results, key = { "${it.latitude},${it.longitude},${it.name}" }) { place ->
                    ResultRow(Icons.Filled.Place, place.name, place.coordinatesText) { onPick(place) }
                }
            }
        }
    }
}

@Composable
private fun ResultRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
