package com.gpsswitch.locationchanger.simulation

import android.Manifest
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Process
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.gpsswitch.locationchanger.domain.model.AppError
import com.gpsswitch.locationchanger.domain.model.Place
import com.gpsswitch.locationchanger.domain.model.SimulationState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The one place that knows whether a simulation is running.
 * Screens read [state]; the service writes it.
 */
object SimulationController {
    private val _state = MutableStateFlow<SimulationState>(SimulationState.Idle)
    val state: StateFlow<SimulationState> = _state.asStateFlow()

    /** Problems found by the service while running (for example the mock app was unselected). */
    private val _serviceError = MutableStateFlow<AppError?>(null)
    val serviceError: StateFlow<AppError?> = _serviceError.asStateFlow()

    internal fun setRunning(place: Place) { _state.value = SimulationState.Running(place, System.currentTimeMillis()) }
    internal fun setIdle() { _state.value = SimulationState.Idle }
    internal fun reportError(error: AppError) { _serviceError.value = error }
    fun clearServiceError() { _serviceError.value = null }

    /** Checks everything needed before starting. Returns the first problem, or null when ready. */
    fun checkReady(context: Context): AppError? = when {
        !hasLocationPermission(context) -> AppError.PermissionDenied
        !isLocationOn(context) -> AppError.GpsDisabled
        !isMockAppSelected(context) -> AppError.MockNotConfigured
        else -> null
    }

    fun start(context: Context, place: Place) {
        val intent = Intent(context, MockLocationService::class.java)
            .setAction(MockLocationService.ACTION_START)
            .putExtra(MockLocationService.EXTRA_NAME, place.name)
            .putExtra(MockLocationService.EXTRA_LAT, place.latitude)
            .putExtra(MockLocationService.EXTRA_LNG, place.longitude)
        ContextCompat.startForegroundService(context, intent)
    }

    fun stop(context: Context) {
        context.startService(Intent(context, MockLocationService::class.java).setAction(MockLocationService.ACTION_STOP))
    }

    fun hasLocationPermission(context: Context) =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun isLocationOn(context: Context): Boolean {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        return LocationManagerCompat.isLocationEnabled(lm)
    }

    /** True when this app is chosen in Developer options > "Select mock location app". */
    fun isMockAppSelected(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_MOCK_LOCATION, Process.myUid(), context.packageName)
            } else {
                @Suppress("DEPRECATION")
                appOps.checkOpNoThrow(AppOpsManager.OPSTR_MOCK_LOCATION, Process.myUid(), context.packageName)
            }
        } catch (e: SecurityException) {
            AppOpsManager.MODE_ERRORED
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun isOnline(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
