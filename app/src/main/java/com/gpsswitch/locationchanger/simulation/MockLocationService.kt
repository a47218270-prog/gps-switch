package com.gpsswitch.locationchanger.simulation

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Criteria
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.google.android.gms.location.LocationServices
import com.gpsswitch.locationchanger.MainActivity
import com.gpsswitch.locationchanger.R
import com.gpsswitch.locationchanger.domain.model.AppError
import com.gpsswitch.locationchanger.domain.model.Place
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.random.Random

/**
 * The simulation engine. While it runs it tells Android, once a second, that the phone is at the chosen place.
 * It feeds two channels so most apps see the new location:
 *  1. Android's own GPS and network providers (test providers),
 *  2. Google Play services' fused location (setMockMode + setMockLocation), when available.
 * It runs as a foreground service with a notification, so Android does not stop it in the background.
 */
class MockLocationService : Service() {

    companion object {
        const val ACTION_START = "com.gpsswitch.locationchanger.START"
        const val ACTION_STOP = "com.gpsswitch.locationchanger.STOP"
        const val EXTRA_NAME = "name"
        const val EXTRA_LAT = "lat"
        const val EXTRA_LNG = "lng"
        private const val CHANNEL_ID = "simulation"
        private const val NOTIFICATION_ID = 7
        private const val TAG = "MockLocationService"
        private val PROVIDERS = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var loop: Job? = null
    private var stoppedByUser = false
    private val locationManager by lazy { getSystemService(Context.LOCATION_SERVICE) as LocationManager }
    private val fused by lazy { LocationServices.getFusedLocationProviderClient(this) }
    private var fusedReady = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stoppedByUser = true
                shutdown()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val place = Place(
                    name = intent.getStringExtra(EXTRA_NAME) ?: "",
                    latitude = intent.getDoubleExtra(EXTRA_LAT, Double.NaN),
                    longitude = intent.getDoubleExtra(EXTRA_LNG, Double.NaN)
                )
                startInForeground(place)
                if (place.latitude !in -90.0..90.0 || place.longitude !in -180.0..180.0) {
                    SimulationController.reportError(AppError.InvalidCoordinates)
                    stoppedByUser = true
                    shutdown()
                } else {
                    begin(place)
                }
            }
            else -> {
                // Restarted by Android without a place (should not happen with START_NOT_STICKY).
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun startInForeground(place: Place) {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0
        ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(place), type)
    }

    @SuppressLint("MissingPermission")
    private fun begin(place: Place) {
        loop?.cancel()
        if (!setUpProviders()) {
            SimulationController.reportError(AppError.MockNotConfigured)
            stoppedByUser = true
            shutdown()
            return
        }
        fusedReady = try {
            fused.setMockMode(true)
            true
        } catch (e: Exception) {
            Log.w(TAG, "Fused mock mode unavailable", e)
            false
        }
        SimulationController.clearServiceError()
        SimulationController.setRunning(place)
        loop = scope.launch {
            while (isActive) {
                try {
                    push(place)
                } catch (e: SecurityException) {
                    // The user unselected this app in Developer options while running.
                    SimulationController.reportError(AppError.MockNotConfigured)
                    stoppedByUser = true
                    scope.launch(Dispatchers.Main) { shutdown() }
                    break
                }
                delay(1000)
            }
        }
    }

    /** Registers the test providers. Returns false if Android refuses (app not chosen as mock app). */
    // Criteria.POWER_LOW / ACCURACY_FINE have the same values (1) as the newer ProviderProperties constants.
    @SuppressLint("WrongConstant")
    private fun setUpProviders(): Boolean {
        for (provider in PROVIDERS) {
            try {
                try { locationManager.removeTestProvider(provider) } catch (ignored: IllegalArgumentException) { }
                @Suppress("DEPRECATION")
                locationManager.addTestProvider(
                    provider, false, false, false, false, true, true, true,
                    Criteria.POWER_LOW, Criteria.ACCURACY_FINE
                )
                locationManager.setTestProviderEnabled(provider, true)
            } catch (e: SecurityException) {
                return false
            } catch (e: IllegalArgumentException) {
                Log.w(TAG, "Provider $provider not available", e)
            }
        }
        return true
    }

    @SuppressLint("MissingPermission")
    private fun push(place: Place) {
        // A tiny natural wobble (under 1 meter) so the position looks like a real GPS reading.
        val lat = place.latitude + (Random.nextDouble() - 0.5) * 0.000008
        val lng = place.longitude + (Random.nextDouble() - 0.5) * 0.000008
        for (provider in PROVIDERS) {
            try {
                locationManager.setTestProviderLocation(provider, makeLocation(provider, lat, lng))
            } catch (e: IllegalArgumentException) {
                // Provider not registered on this phone; skip it.
            }
        }
        if (fusedReady) {
            try { fused.setMockLocation(makeLocation("fused", lat, lng)) } catch (e: Exception) { Log.w(TAG, "Fused push failed", e) }
        }
    }

    private fun makeLocation(provider: String, lat: Double, lng: Double) = Location(provider).apply {
        latitude = lat
        longitude = lng
        altitude = 600.0
        accuracy = 3f + Random.nextFloat() * 2f
        bearing = 0f
        speed = 0f
        time = System.currentTimeMillis()
        elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            bearingAccuracyDegrees = 0.1f
            verticalAccuracyMeters = 0.1f
            speedAccuracyMetersPerSecond = 0.01f
        }
    }

    @SuppressLint("MissingPermission")
    private fun shutdown() {
        loop?.cancel()
        loop = null
        for (provider in PROVIDERS) {
            try { locationManager.removeTestProvider(provider) } catch (ignored: Exception) { }
        }
        if (fusedReady) {
            try { fused.setMockMode(false) } catch (ignored: Exception) { }
            fusedReady = false
        }
        SimulationController.setIdle()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        if (!stoppedByUser && loop != null) {
            // Android or the user swiped the service away: clean up and tell the app.
            SimulationController.reportError(AppError.ServiceStopped)
            shutdown()
        }
        scope.cancel()
        super.onDestroy()
    }

    private fun buildNotification(place: Place): Notification {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, getString(R.string.notification_channel), NotificationManager.IMPORTANCE_LOW)
            )
        }
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, MockLocationService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_location)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(place.name.ifBlank { place.coordinatesText })
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .addAction(0, getString(R.string.stop_simulation), stop)
            .build()
    }
}
