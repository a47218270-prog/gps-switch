package com.gpsswitch.locationchanger

import android.app.Application
import com.gpsswitch.locationchanger.data.PlaceRepository
import com.gpsswitch.locationchanger.data.geocoding.Geocoder
import com.gpsswitch.locationchanger.data.local.AppDatabase
import com.gpsswitch.locationchanger.data.settings.SettingsRepository
import org.osmdroid.config.Configuration

/**
 * Runs once when the app starts. It creates the shared objects every screen uses
 * (database, settings, search) and sets up the OpenStreetMap map library.
 */
class GpsSwitchApp : Application() {
    val database by lazy { AppDatabase.create(this) }
    val places by lazy { PlaceRepository(database.placeDao()) }
    val settings by lazy { SettingsRepository(this) }
    val geocoder by lazy { Geocoder() }

    override fun onCreate() {
        super.onCreate()
        Configuration.getInstance().apply {
            load(this@GpsSwitchApp, getSharedPreferences("osmdroid", MODE_PRIVATE))
            // OpenStreetMap asks every app to identify itself.
            userAgentValue = "$packageName/${BuildConfig.VERSION_NAME}"
            osmdroidBasePath = cacheDir.resolve("osmdroid")
            osmdroidTileCache = cacheDir.resolve("osmdroid/tiles")
        }
    }
}
