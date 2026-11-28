package com.gpsswitch.locationchanger

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gpsswitch.locationchanger.domain.model.Place
import com.gpsswitch.locationchanger.presentation.MainViewModel
import com.gpsswitch.locationchanger.presentation.navigation.AppNavigation
import com.gpsswitch.locationchanger.presentation.theme.GpsSwitchTheme

/**
 * The single screen host of the app. Every screen is a Compose function drawn inside it.
 * It extends AppCompatActivity (not ComponentActivity) so the in-app Arabic/English switch
 * works on every Android version from 8.0 up.
 */
class MainActivity : AppCompatActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val darkTheme by vm.darkTheme.collectAsStateWithLifecycle()
            GpsSwitchTheme(darkTheme = darkTheme) {
                AppNavigation(vm)
            }
        }
        if (savedInstanceState == null) handleTestIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleTestIntent(intent)
    }

    /**
     * Test builds only: lets the automatic test on GitHub start a simulation without tapping,
     * with: am start -a com.gpsswitch.locationchanger.TEST_SIMULATE --ed lat 24.4672 --ed lng 39.6111
     * The final app (release build) ignores this.
     */
    private fun handleTestIntent(intent: Intent?) {
        if (!BuildConfig.DEBUG || intent?.action != "com.gpsswitch.locationchanger.TEST_SIMULATE") return
        val lat = intent.getDoubleExtra("lat", Double.NaN)
        val lng = intent.getDoubleExtra("lng", Double.NaN)
        vm.startSimulation(Place("Test", lat, lng))
    }
}
