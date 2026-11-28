package com.gpsswitch.locationchanger.domain.model

/** A point on Earth. Latitude goes from -90 to 90, longitude from -180 to 180. */
data class Coordinates(val latitude: Double, val longitude: Double)

/** The result of checking what the user typed in the latitude and longitude boxes. */
sealed interface CoordinateInput {
    /** Both boxes are still empty: show no error yet. */
    data object Empty : CoordinateInput
    data class Valid(val coordinates: Coordinates) : CoordinateInput
    data class Invalid(val latitudeWrong: Boolean, val longitudeWrong: Boolean) : CoordinateInput
}

/**
 * Checks typed text. Accepts a comma as the decimal sign and Arabic-Indic digits (٠-٩),
 * because many Arabic keyboards type those.
 */
fun parseCoordinates(latitudeText: String, longitudeText: String): CoordinateInput {
    if (latitudeText.isBlank() && longitudeText.isBlank()) return CoordinateInput.Empty
    val lat = toNumber(latitudeText)?.takeIf { it in -90.0..90.0 }
    val lng = toNumber(longitudeText)?.takeIf { it in -180.0..180.0 }
    return if (lat != null && lng != null) {
        CoordinateInput.Valid(Coordinates(lat, lng))
    } else {
        CoordinateInput.Invalid(latitudeWrong = lat == null, longitudeWrong = lng == null)
    }
}

private fun toNumber(text: String): Double? {
    val normalized = buildString {
        for (c in text.trim()) {
            append(
                when (c) {
                    in '٠'..'٩' -> '0' + (c - '٠')
                    in '۰'..'۹' -> '0' + (c - '۰')
                    ',', '٫' -> '.'
                    '−' -> '-'
                    else -> c
                }
            )
        }
    }
    return normalized.toDoubleOrNull()?.takeIf { it.isFinite() }
}
