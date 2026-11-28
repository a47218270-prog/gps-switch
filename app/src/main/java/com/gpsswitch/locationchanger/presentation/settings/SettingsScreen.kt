package com.gpsswitch.locationchanger.presentation.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.DeveloperMode
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.gpsswitch.locationchanger.simulation.SimulationController
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.gpsswitch.locationchanger.BuildConfig
import com.gpsswitch.locationchanger.R
import com.gpsswitch.locationchanger.presentation.components.ScreenTitle
import com.gpsswitch.locationchanger.presentation.components.SectionCard
import com.gpsswitch.locationchanger.presentation.components.SectionLabel
import com.gpsswitch.locationchanger.presentation.util.toggleAppLanguage

/** Theme, language, the mock-location setup shortcut, and the app version. */
@Composable
fun SettingsScreen(
    darkTheme: Boolean,
    onDarkTheme: (Boolean) -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    // Re-checked every time the screen comes back (after visiting Developer options).
    var mockReady by remember { mutableStateOf(SimulationController.isMockAppSelected(context)) }
    LifecycleResumeEffect(Unit) {
        mockReady = SimulationController.isMockAppSelected(context)
        onPauseOrDispose { }
    }
    val colors = MaterialTheme.colorScheme
    val developerMissing = stringResource(R.string.settings_developer_missing)

    Column(
        Modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        ScreenTitle(stringResource(R.string.nav_settings))

        SectionLabel(stringResource(R.string.settings_appearance))
        SectionCard {
            SettingRow(Icons.Filled.DarkMode, stringResource(R.string.settings_dark_mode)) {
                Switch(checked = darkTheme, onCheckedChange = onDarkTheme)
            }
            HorizontalDivider(Modifier.padding(vertical = 12.dp), color = colors.outline)
            SettingRow(Icons.Filled.Translate, stringResource(R.string.settings_language), stringResource(R.string.settings_language_value)) {
                FilledTonalButton(onClick = ::toggleAppLanguage, shape = MaterialTheme.shapes.small) {
                    Text(stringResource(R.string.language_toggle))
                }
            }
        }

        SectionLabel(stringResource(R.string.settings_mock_section))
        SectionCard {
            SettingRow(Icons.Filled.DeveloperMode, stringResource(R.string.settings_mock_title), stringResource(R.string.settings_mock_body))
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (mockReady) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
                    contentDescription = null,
                    tint = if (mockReady) colors.primary else colors.error
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(if (mockReady) R.string.settings_mock_ready else R.string.settings_mock_not_ready),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (mockReady) colors.primary else colors.error
                )
            }
            Spacer(Modifier.height(12.dp))
            OutlinedButton(
                onClick = { if (!openDeveloperOptions(context)) onMessage(developerMissing) },
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = MaterialTheme.shapes.medium
            ) {
                Text(stringResource(R.string.settings_open_developer))
            }
        }

        SectionLabel(stringResource(R.string.settings_about))
        SectionCard {
            SettingRow(Icons.Filled.Info, stringResource(R.string.app_name), stringResource(R.string.settings_version, BuildConfig.VERSION_NAME))
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.settings_osm_credit), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun SettingRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    trailing: @Composable (() -> Unit)? = null
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(10.dp))
            trailing()
        }
    }
}

/** Opens Developer options. Returns false when the phone has them switched off. */
private fun openDeveloperOptions(context: Context): Boolean {
    val enabled = Settings.Global.getInt(context.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1
    if (!enabled) return false
    return try {
        context.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: ActivityNotFoundException) {
        false
    }
}
