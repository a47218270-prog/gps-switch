package com.gpsswitch.locationchanger

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.gpsswitch.locationchanger.presentation.home.WelcomeScreen
import com.gpsswitch.locationchanger.presentation.theme.GpsSwitchTheme

/**
 * The single screen host of the app. Every screen is a Compose function drawn inside it.
 * It extends AppCompatActivity (not ComponentActivity) so the in-app Arabic/English switch
 * works on every Android version from 8.0 up.
 */
class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            // Dark is the default. In Phase 6 this choice is saved with DataStore.
            var darkTheme by rememberSaveable { mutableStateOf(true) }
            GpsSwitchTheme(darkTheme = darkTheme) {
                WelcomeScreen(
                    darkTheme = darkTheme,
                    onToggleTheme = { darkTheme = !darkTheme }
                )
            }
        }
    }
}
