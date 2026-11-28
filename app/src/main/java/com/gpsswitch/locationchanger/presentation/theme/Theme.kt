package com.gpsswitch.locationchanger.presentation.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val DarkColors = darkColorScheme(
    primary = AccentGreen,
    onPrimary = NavyBlack,
    secondary = AccentBlue,
    onSecondary = TextOnDark,
    tertiary = AccentSky,
    background = NavyBlack,
    onBackground = TextOnDark,
    surface = NavyDeep,
    onSurface = TextOnDark,
    surfaceVariant = NavySurface,
    onSurfaceVariant = TextMutedOnDark,
    outline = NavyOutline,
    error = ErrorRed
)

private val LightColors = lightColorScheme(
    primary = AccentGreenDark,
    onPrimary = LightSurface,
    secondary = AccentBlue,
    onSecondary = LightSurface,
    tertiary = AccentSky,
    background = LightBackground,
    onBackground = TextOnLight,
    surface = LightSurface,
    onSurface = TextOnLight,
    surfaceVariant = LightCard,
    onSurfaceVariant = TextMutedOnLight,
    outline = LightOutline,
    error = ErrorRed
)

// Rounded cards and buttons everywhere.
val GpsSwitchShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(26.dp)
)

@Composable
fun GpsSwitchTheme(darkTheme: Boolean = true, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = GpsSwitchTypography,
        shapes = GpsSwitchShapes,
        content = content
    )
}
