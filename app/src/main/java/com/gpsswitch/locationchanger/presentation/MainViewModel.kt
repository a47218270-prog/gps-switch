package com.gpsswitch.locationchanger.presentation

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.gpsswitch.locationchanger.GpsSwitchApp
import com.gpsswitch.locationchanger.domain.model.AppError
import com.gpsswitch.locationchanger.domain.model.ArabCountries
import com.gpsswitch.locationchanger.domain.model.Country
import com.gpsswitch.locationchanger.domain.model.Place
import com.gpsswitch.locationchanger.domain.model.SimulationState
import com.gpsswitch.locationchanger.simulation.SimulationController
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.IOException

/** What the search screen shows. */
data class SearchUiState(
    val query: String = "",
    val loading: Boolean = false,
    val results: List<Place> = emptyList(),
    val searched: Boolean = false
)

/**
 * The shared brain of the screens (MVVM): it holds the chosen place, the simulation state,
 * favorites, recent places, search and settings, and turns problems into [AppError]s.
 */
class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as GpsSwitchApp
    private val places = app.places
    private val settings = app.settings
    private val geocoder = app.geocoder

    val darkTheme: StateFlow<Boolean> = settings.darkTheme.stateIn(viewModelScope, SharingStarted.Eagerly, true)
    val simulation: StateFlow<SimulationState> = SimulationController.state
    val favorites: StateFlow<List<Place>> = places.favorites.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val recents: StateFlow<List<Place>> = places.recents.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _selected = MutableStateFlow<Place?>(null)
    val selected: StateFlow<Place?> = _selected.asStateFlow()

    /** Whether the chosen place is already a favorite (for the star button). */
    val selectedIsFavorite: StateFlow<Boolean> = combine(_selected, favorites) { sel, favs ->
        sel != null && favs.any { it.near(sel) }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val country: StateFlow<Country> = settings.country
        .map { code -> ArabCountries.firstOrNull { it.code == code } ?: ArabCountries.first() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, ArabCountries.first())

    private val _search = MutableStateFlow(SearchUiState())
    val search: StateFlow<SearchUiState> = _search.asStateFlow()
    private var searchJob: Job? = null

    private val _error = MutableStateFlow<AppError?>(null)
    /** The problem to show right now, from the app or from the running service. */
    val error: StateFlow<AppError?> = combine(_error, SimulationController.serviceError) { mine, service -> mine ?: service }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    init {
        viewModelScope.launch {
            // The app was closed while simulating and the system stopped the service.
            if (settings.wasSimulationRunning() && simulation.value is SimulationState.Idle) {
                settings.setSimulationRunning(false)
                _error.value = AppError.ServiceStopped
            }
            // Then keep the saved flag in step with the real state.
            simulation.collect { state ->
                settings.setSimulationRunning(state is SimulationState.Running)
                if (state is SimulationState.Running) _selected.value = _selected.value ?: state.place
            }
        }
    }

    fun select(place: Place) { _selected.value = place }

    /** The user tapped the map: select the point now, then look up its name. */
    fun selectPoint(latitude: Double, longitude: Double, arabic: Boolean) {
        val point = Place(name = "", latitude = latitude, longitude = longitude)
        _selected.value = point
        viewModelScope.launch {
            val name = try { geocoder.reverse(latitude, longitude, arabic) } catch (e: IOException) { null } catch (e: Exception) { null }
            if (name != null && _selected.value == point) _selected.value = point.copy(name = name)
        }
    }

    fun setDarkTheme(value: Boolean) = viewModelScope.launch { settings.setDarkTheme(value) }

    fun setCountry(country: Country) = viewModelScope.launch {
        settings.setCountry(country.code)
        if (_search.value.query.isNotBlank()) runSearch(arabicFor(country))
    }

    fun onQueryChange(text: String, arabic: Boolean) {
        _search.value = _search.value.copy(query = text)
        searchJob?.cancel()
        if (text.trim().length >= 2) {
            searchJob = viewModelScope.launch {
                delay(900) // waits until the user stops typing (Nominatim allows 1 search a second)
                doSearch(text, arabic)
            }
        } else {
            _search.value = _search.value.copy(results = emptyList(), searched = false, loading = false)
        }
    }

    fun runSearch(arabic: Boolean) {
        searchJob?.cancel()
        val q = _search.value.query
        if (q.isBlank()) return
        searchJob = viewModelScope.launch { doSearch(q, arabic) }
    }

    private suspend fun doSearch(query: String, arabic: Boolean) {
        if (!SimulationController.isOnline(app)) {
            _error.value = AppError.NetworkFailure
            return
        }
        _search.value = _search.value.copy(loading = true)
        try {
            val results = geocoder.search(query, country.value.code, arabic)
            _search.value = _search.value.copy(loading = false, results = results, searched = true)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            _search.value = _search.value.copy(loading = false)
            _error.value = AppError.NetworkFailure
        }
    }

    /** Saves the chosen place as a favorite pin with the name the user typed. */
    fun saveFavorite(name: String) = viewModelScope.launch {
        val place = _selected.value ?: return@launch
        val named = place.copy(name = name.trim().ifBlank { place.name }).withFallbackName()
        _selected.value = named
        if (!places.isFavorite(named)) places.toggleFavorite(named)
    }

    fun unfavoriteSelected() = viewModelScope.launch {
        _selected.value?.let { places.removeFavorite(it) }
    }

    fun removeFavorite(place: Place) = viewModelScope.launch { places.removeFavorite(place) }

    /** Called after permissions were asked. Checks everything, then starts the service. */
    fun startSimulation(place: Place? = _selected.value) {
        val target = place?.withFallbackName() ?: return
        if (target.latitude !in -90.0..90.0 || target.longitude !in -180.0..180.0) {
            _error.value = AppError.InvalidCoordinates
            return
        }
        val problem = SimulationController.checkReady(app)
        if (problem != null) {
            _error.value = problem
            return
        }
        _error.value = null
        SimulationController.clearServiceError()
        _selected.value = target
        SimulationController.start(app, target)
        viewModelScope.launch { places.markUsed(target) }
    }

    fun stopSimulation() {
        SimulationController.stop(app)
    }

    fun showError(error: AppError) { _error.value = error }

    fun dismissError() {
        _error.value = null
        SimulationController.clearServiceError()
    }

    private fun arabicFor(@Suppress("UNUSED_PARAMETER") c: Country) =
        java.util.Locale.getDefault().language == "ar"

    private fun Place.withFallbackName() = if (name.isBlank()) copy(name = coordinatesText) else this
}

/** Same spot within about 1 meter. */
fun Place.near(other: Place) =
    kotlin.math.abs(latitude - other.latitude) < 0.00001 && kotlin.math.abs(longitude - other.longitude) < 0.00001
