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
    /** "24.46720, 39.61110" */
    val coordinatesText get() = "%.5f, %.5f".format(java.util.Locale.US, latitude, longitude)
}
