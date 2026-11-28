package com.gpsswitch.locationchanger.data

import com.gpsswitch.locationchanger.data.local.PlaceDao
import com.gpsswitch.locationchanger.data.local.PlaceEntity
import com.gpsswitch.locationchanger.domain.model.Place
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Favorites and recent places, stored on the phone with Room. */
class PlaceRepository(private val dao: PlaceDao) {
    val favorites: Flow<List<Place>> = dao.favorites().map { list -> list.map { it.toPlace() } }
    val recents: Flow<List<Place>> = dao.recents().map { list -> list.map { it.toPlace() } }

    suspend fun markUsed(place: Place) {
        val existing = dao.findAt(place.latitude, place.longitude)
        val now = System.currentTimeMillis()
        if (existing == null) {
            dao.insert(PlaceEntity(name = place.name, latitude = place.latitude, longitude = place.longitude, lastUsedAt = now))
        } else {
            dao.update(existing.copy(lastUsedAt = now))
        }
    }

    /** Adds or removes the place from Favorites. Returns true when it is now a favorite. */
    suspend fun toggleFavorite(place: Place): Boolean {
        val existing = dao.findAt(place.latitude, place.longitude)
        return if (existing == null) {
            dao.insert(PlaceEntity(name = place.name, latitude = place.latitude, longitude = place.longitude, favorite = true))
            true
        } else {
            val updated = existing.copy(favorite = !existing.favorite, name = place.name)
            if (!updated.favorite && updated.lastUsedAt == 0L) dao.delete(existing.id) else dao.update(updated)
            updated.favorite
        }
    }

    suspend fun isFavorite(place: Place): Boolean = dao.findAt(place.latitude, place.longitude)?.favorite == true

    suspend fun removeFavorite(place: Place) {
        val existing = dao.findAt(place.latitude, place.longitude) ?: return
        if (existing.lastUsedAt == 0L) dao.delete(existing.id) else dao.update(existing.copy(favorite = false))
    }
}
