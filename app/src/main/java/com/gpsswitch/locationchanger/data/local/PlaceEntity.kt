package com.gpsswitch.locationchanger.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.gpsswitch.locationchanger.domain.model.Place

/** One saved place. favorite = shown in Favorites. lastUsedAt > 0 = shown in Recent places. */
@Entity(tableName = "places")
data class PlaceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val favorite: Boolean = false,
    val lastUsedAt: Long = 0
) {
    fun toPlace() = Place(name, latitude, longitude, id, favorite)
}
