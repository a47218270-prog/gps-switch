package com.gpsswitch.locationchanger.presentation.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.gpsswitch.locationchanger.R
import com.gpsswitch.locationchanger.domain.model.AppError

/** The message and the fix button for each problem. */
private data class ErrorInfo(val title: Int, val body: Int, val action: Int?)

private fun AppError.info() = when (this) {
    AppError.PermissionDenied -> ErrorInfo(R.string.err_permission_title, R.string.err_permission_body, R.string.action_open_app_settings)
    AppError.GpsDisabled -> ErrorInfo(R.string.err_gps_title, R.string.err_gps_body, R.string.action_open_location)
    AppError.MockNotConfigured -> ErrorInfo(R.string.err_mock_title, R.string.err_mock_body, R.string.settings_open_developer)
    AppError.MapUnavailable -> ErrorInfo(R.string.err_map_title, R.string.err_map_body, null)
    AppError.NetworkFailure -> ErrorInfo(R.string.err_network_title, R.string.err_network_body, null)
    AppError.InvalidCoordinates -> ErrorInfo(R.string.err_coords_title, R.string.err_coords_body, null)
    AppError.ServiceStopped -> ErrorInfo(R.string.err_service_title, R.string.err_service_body, null)
    AppError.NoResults -> ErrorInfo(R.string.err_no_results_title, R.string.err_no_results_body, null)
}

/** A red card that explains a problem in plain words, with a button that opens the right settings page. */
@Composable
fun ErrorBanner(error: AppError, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val info = error.info()
    val red = MaterialTheme.colorScheme.error
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = red.copy(alpha = 0.14f))
    ) {
        Row(Modifier.padding(start = 16.dp, top = 12.dp, end = 4.dp, bottom = 8.dp), verticalAlignment = Alignment.Top) {
            Icon(Icons.Filled.ErrorOutline, contentDescription = null, tint = red, modifier = Modifier.padding(top = 2.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(info.title), style = MaterialTheme.typography.titleMedium, color = red)
                Text(stringResource(info.body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                if (info.action != null) {
                    TextButton(onClick = { openFix(context, error); onDismiss() }) {
                        Text(stringResource(info.action), color = red)
                    }
                }
            }
            IconButton(onClick = onDismiss) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_close), tint = Color.Gray)
            }
        }
    }
}

private fun openFix(context: Context, error: AppError) {
    val intent = when (error) {
        AppError.PermissionDenied -> Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
        AppError.GpsDisabled -> Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
        AppError.MockNotConfigured -> Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
        else -> return
    }
    try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: ActivityNotFoundException) {
        context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
