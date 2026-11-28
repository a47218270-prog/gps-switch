package com.gpsswitch.locationchanger.presentation.navigation

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.gpsswitch.locationchanger.R
import com.gpsswitch.locationchanger.domain.model.AppError
import com.gpsswitch.locationchanger.domain.model.Place
import com.gpsswitch.locationchanger.presentation.MainViewModel
import com.gpsswitch.locationchanger.presentation.favorites.FavoritesScreen
import com.gpsswitch.locationchanger.presentation.home.HomeScreen
import com.gpsswitch.locationchanger.presentation.map.MapScreen
import com.gpsswitch.locationchanger.presentation.search.SearchScreen
import com.gpsswitch.locationchanger.presentation.settings.SettingsScreen
import com.gpsswitch.locationchanger.simulation.SimulationController
import kotlinx.coroutines.launch

/** The four tabs of the bottom bar. */
enum class Tab(val route: String, @StringRes val label: Int, val selectedIcon: ImageVector, val icon: ImageVector) {
    Home("home", R.string.nav_home, Icons.Filled.Home, Icons.Outlined.Home),
    Map("map", R.string.nav_map, Icons.Filled.Map, Icons.Outlined.Map),
    Favorites("favorites", R.string.nav_favorites, Icons.Filled.Star, Icons.Outlined.StarBorder),
    Settings("settings", R.string.nav_settings, Icons.Filled.Settings, Icons.Outlined.Settings)
}

private const val SEARCH_ROUTE = "search"

/** The app frame: the current screen, the bottom bar, short messages, and the permission requests. */
@Composable
fun AppNavigation(vm: MainViewModel) {
    val navController = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val arabic = LocalConfiguration.current.locales[0].language == "ar"

    val darkTheme by vm.darkTheme.collectAsStateWithLifecycle()
    val simulation by vm.simulation.collectAsStateWithLifecycle()
    val selected by vm.selected.collectAsStateWithLifecycle()
    val selectedIsFavorite by vm.selectedIsFavorite.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val recents by vm.recents.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val country by vm.country.collectAsStateWithLifecycle()
    val search by vm.search.collectAsStateWithLifecycle()

    var online by remember { mutableStateOf(SimulationController.isOnline(context)) }
    LifecycleResumeEffect(Unit) {
        online = SimulationController.isOnline(context)
        onPauseOrDispose { }
    }

    // Asks for location (and, on Android 13+, notification) permission, then starts.
    var pending by remember { mutableStateOf<Place?>(null) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val fine = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            SimulationController.hasLocationPermission(context)
        val place = pending
        pending = null
        if (fine) vm.startSimulation(place) else vm.showError(AppError.PermissionDenied)
    }
    val start: (Place?) -> Unit = { place ->
        val target = place ?: selected
        if (target != null) {
            val needed = buildList {
                if (!SimulationController.hasLocationPermission(context)) {
                    add(Manifest.permission.ACCESS_FINE_LOCATION)
                    add(Manifest.permission.ACCESS_COARSE_LOCATION)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) add(Manifest.permission.POST_NOTIFICATIONS)
            }
            if (needed.isEmpty()) vm.startSimulation(target) else { pending = target; permissionLauncher.launch(needed.toTypedArray()) }
        }
    }
    val showMessage: (String) -> Unit = { text ->
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(text)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = { BottomBar(navController) }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            NavHost(navController = navController, startDestination = Tab.Home.route) {
                composable(Tab.Home.route) {
                    HomeScreen(
                        simulation = simulation,
                        selected = selected,
                        recents = recents,
                        error = error,
                        onDismissError = vm::dismissError,
                        onStart = { start(null) },
                        onStop = vm::stopSimulation,
                        onPickRecent = { vm.select(it); navController.goTo(Tab.Map) },
                        onOpenMap = { navController.goTo(Tab.Map) },
                        onOpenSearch = { navController.navigate(SEARCH_ROUTE) },
                        onOpenFavorites = { navController.goTo(Tab.Favorites) }
                    )
                }
                composable(Tab.Map.route) {
                    MapScreen(
                        darkTheme = darkTheme,
                        selected = selected,
                        selectedIsFavorite = selectedIsFavorite,
                        simulation = simulation,
                        error = error,
                        online = online,
                        onDismissError = vm::dismissError,
                        onTap = { lat, lng -> vm.selectPoint(lat, lng, arabic) },
                        onEnterCoordinates = { lat, lng -> vm.selectPoint(lat, lng, arabic) },
                        onOpenSearch = { navController.navigate(SEARCH_ROUTE) },
                        favorites = favorites,
                        onPickFavorite = { vm.select(it) },
                        onSaveFavorite = { vm.saveFavorite(it) },
                        onRemoveFavorite = { vm.unfavoriteSelected() },
                        onStart = { start(null) },
                        onStop = vm::stopSimulation
                    )
                }
                composable(SEARCH_ROUTE) {
                    SearchScreen(
                        arabic = arabic,
                        country = country,
                        state = search,
                        error = error,
                        onDismissError = vm::dismissError,
                        onBack = { navController.popBackStack() },
                        onCountry = { vm.setCountry(it) },
                        onQuery = { vm.onQueryChange(it, arabic) },
                        onSubmit = { vm.runSearch(arabic) },
                        // Close the search first, so the Map tab does not reopen it later.
                        onPick = { vm.select(it); navController.popBackStack(); navController.goTo(Tab.Map) }
                    )
                }
                composable(Tab.Favorites.route) {
                    FavoritesScreen(
                        favorites = favorites,
                        simulation = simulation,
                        onOpen = { vm.select(it); navController.goTo(Tab.Map) },
                        onStart = { vm.select(it); start(it) },
                        onStop = vm::stopSimulation,
                        onRemove = vm::removeFavorite,
                        onOpenMap = { navController.goTo(Tab.Map) }
                    )
                }
                composable(Tab.Settings.route) {
                    SettingsScreen(
                        darkTheme = darkTheme,
                        onDarkTheme = { vm.setDarkTheme(it) },
                        onMessage = showMessage
                    )
                }
            }
        }
    }
}

@Composable
private fun BottomBar(navController: NavHostController) {
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val colors = MaterialTheme.colorScheme
    NavigationBar(containerColor = colors.surface) {
        Tab.entries.forEach { tab ->
            val selected = currentRoute == tab.route
            NavigationBarItem(
                selected = selected,
                onClick = { navController.goTo(tab) },
                icon = { Icon(if (selected) tab.selectedIcon else tab.icon, contentDescription = null) },
                label = { Text(stringResource(tab.label)) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = colors.onPrimary,
                    indicatorColor = colors.primary,
                    selectedTextColor = colors.primary,
                    unselectedIconColor = colors.onSurfaceVariant,
                    unselectedTextColor = colors.onSurfaceVariant
                )
            )
        }
    }
}

/** Opens a tab the standard way: one copy of each tab, and Back returns to Home. */
private fun NavHostController.goTo(tab: Tab) {
    navigate(tab.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
