package com.gpsswitch.locationchanger.data.geocoding

import com.gpsswitch.locationchanger.BuildConfig
import com.gpsswitch.locationchanger.domain.model.Place
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Finds places by name (countries, cities, neighborhoods) and names a tapped point,
 * using OpenStreetMap's free Nominatim service. No key is needed.
 * Nominatim asks apps to send a clear name (User-Agent) and to search at most once a second.
 */
class Geocoder {
    private val json = Json { ignoreUnknownKeys = true }
    private val userAgent = buildString {
        append("GPSSwitch/").append(BuildConfig.VERSION_NAME).append(" (Android; ").append(BuildConfig.APPLICATION_ID)
        if (BuildConfig.GEOCODER_CONTACT.contains("@")) append("; ").append(BuildConfig.GEOCODER_CONTACT)
        append(")")
    }

    @Serializable
    private data class Result(
        val lat: String,
        val lon: String,
        val name: String? = null,
        @SerialName("display_name") val displayName: String = ""
    )

    /** Throws IOException on network problems. */
    suspend fun search(query: String, countryCode: String?, arabic: Boolean): List<Place> {
        val url = buildString {
            append("https://nominatim.openstreetmap.org/search?format=jsonv2&limit=20&q=")
            append(URLEncoder.encode(query.trim(), "UTF-8"))
            append("&accept-language=").append(if (arabic) "ar,en" else "en,ar")
            if (countryCode != null) append("&countrycodes=").append(countryCode)
        }
        val results = json.decodeFromString<List<Result>>(get(url))
        return results.mapNotNull { it.toPlace() }
    }

    /** The name of the place at a point, or null if nothing is known there. Throws IOException on network problems. */
    suspend fun reverse(latitude: Double, longitude: Double, arabic: Boolean): String? {
        val url = "https://nominatim.openstreetmap.org/reverse?format=jsonv2&zoom=16" +
            "&lat=$latitude&lon=$longitude&accept-language=" + (if (arabic) "ar,en" else "en,ar")
        val body = get(url)
        if (body.contains("\"error\"")) return null
        val r = json.decodeFromString<Result>(body)
        return shortName(r)
    }

    private fun Result.toPlace(): Place? {
        val la = lat.toDoubleOrNull() ?: return null
        val lo = lon.toDoubleOrNull() ?: return null
        return Place(name = shortName(this), latitude = la, longitude = lo)
    }

    /** "Quba, Madinah" instead of the very long full address. */
    private fun shortName(r: Result): String {
        val parts = r.displayName.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        val first = r.name?.takeIf { it.isNotBlank() } ?: parts.firstOrNull() ?: ""
        val rest = parts.drop(1).filter { it != first && it.none(Char::isDigit) }.take(2)
        return (listOf(first) + rest).joinToString(", ")
    }

    private suspend fun get(url: String): String = withContext(Dispatchers.IO) {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 10_000
            conn.readTimeout = 15_000
            conn.setRequestProperty("User-Agent", userAgent)
            conn.setRequestProperty("Accept", "application/json")
            if (conn.responseCode !in 200..299) throw IOException("HTTP ${conn.responseCode}")
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}
