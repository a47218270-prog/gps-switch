package com.gpsswitch.locationchanger.domain.model

/** A place the user can simulate: a name and its coordinates. */
data class Place(
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val id: Long = 0,
    val favorite: Boolean = false
) {
    val coordinates get() = Coordinates(latitude, longitude)
    /** "24.46720, 39.61110", kept left-to-right even inside Arabic text. */
    val coordinatesText get() = "\u2066%.5f, %.5f\u2069".format(java.util.Locale.US, latitude, longitude)
}
