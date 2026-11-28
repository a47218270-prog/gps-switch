package com.gpsswitch.locationchanger.presentation.home

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.gpsswitch.locationchanger.R
import com.gpsswitch.locationchanger.presentation.theme.AccentBlue
import com.gpsswitch.locationchanger.presentation.theme.AccentGreen

/**
 * Phase 1 starter screen. It proves the project builds, the theme works,
 * and Arabic (right-to-left) and English both display correctly.
 * It is replaced by the real Home screen in Phase 2.
 */
@Composable
fun WelcomeScreen(darkTheme: Boolean, onToggleTheme: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(colors.background, colors.surface)))
            .safeDrawingPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            PulsingPin()
            Spacer(Modifier.height(24.dp))
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineLarge, color = colors.onBackground)
            Text(stringResource(R.string.app_tagline), style = MaterialTheme.typography.titleMedium, color = colors.secondary)
            Spacer(Modifier.height(28.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = colors.surfaceVariant)
            ) {
                Column(Modifier.padding(20.dp)) {
                    Text(stringResource(R.string.phase1_title), style = MaterialTheme.typography.titleMedium, color = colors.primary)
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.phase1_body), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).background(colors.onSurfaceVariant, CircleShape))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.status_idle), style = MaterialTheme.typography.bodyMedium, color = colors.onSurface)
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FilledTonalButton(onClick = ::toggleLanguage, shape = MaterialTheme.shapes.medium) {
                    Icon(Icons.Filled.Translate, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.language_toggle))
                }
                OutlinedButton(onClick = onToggleTheme, shape = MaterialTheme.shapes.medium) {
                    Icon(if (darkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(if (darkTheme) R.string.theme_toggle_light else R.string.theme_toggle_dark))
                }
            }
        }
    }
}

@Composable
private fun PulsingPin() {
    val transition = rememberInfiniteTransition(label = "pin")
    val scale by transition.animateFloat(
        initialValue = 0.9f,
        targetValue = 1.1f,
        animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse),
        label = "pinScale"
    )
    Box(
        modifier = Modifier
            .size(112.dp)
            .scale(scale)
            .background(Brush.linearGradient(listOf(AccentGreen, AccentBlue)), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(Icons.Filled.LocationOn, contentDescription = null, tint = MaterialTheme.colorScheme.background, modifier = Modifier.size(56.dp))
    }
}

/** Switches between Arabic and English. Android redraws the app and flips it to right-to-left for Arabic. */
private fun toggleLanguage() {
    val current = AppCompatDelegate.getApplicationLocales().toLanguageTags()
    val next = if (current.startsWith("ar")) "en" else "ar"
    AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(next))
}
