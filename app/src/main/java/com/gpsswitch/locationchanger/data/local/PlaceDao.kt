package com.gpsswitch.locationchanger.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PlaceDao {
    @Query("SELECT * FROM places WHERE favorite = 1 ORDER BY name COLLATE NOCASE")
    fun favorites(): Flow<List<PlaceEntity>>

    @Query("SELECT * FROM places WHERE lastUsedAt > 0 ORDER BY lastUsedAt DESC LIMIT 10")
    fun recents(): Flow<List<PlaceEntity>>

    /** Finds the same spot (within about 1 meter) so it is not saved twice. */
    @Query("SELECT * FROM places WHERE ABS(latitude - :lat) < 0.00001 AND ABS(longitude - :lng) < 0.00001 LIMIT 1")
    suspend fun findAt(lat: Double, lng: Double): PlaceEntity?

    @Insert
    suspend fun insert(place: PlaceEntity): Long

    @Update
    suspend fun update(place: PlaceEntity)

    @Query("DELETE FROM places WHERE id = :id")
    suspend fun delete(id: Long)
}
