package com.specialoccasion.reminder.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase
import com.specialoccasion.reminder.data.local.entity.EventEntity
import com.specialoccasion.reminder.data.local.entity.LocationEntity
import com.specialoccasion.reminder.data.local.entity.UserEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AppDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertUser(user: UserEntity)

    @Query("SELECT * FROM users WHERE id = :userId LIMIT 1")
    suspend fun getUserById(userId: Int): UserEntity?

    @Query("DELETE FROM users")
    suspend fun clearUsers()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvents(events: List<EventEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvent(event: EventEntity)

    @Query("SELECT * FROM events ORDER BY LOWER(title) ASC")
    fun observeAllEvents(): Flow<List<EventEntity>>

    @Query("SELECT * FROM events ORDER BY LOWER(title) ASC")
    suspend fun getAllEvents(): List<EventEntity>

    @Query("DELETE FROM events")
    suspend fun clearAllEvents()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLocations(locations: List<LocationEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLocation(location: LocationEntity)

    @Query("SELECT * FROM user_locations WHERE userId = :userId AND recordedDate = :date ORDER BY recordedAt ASC")
    fun observeLocationsByDate(userId: Int, date: String): Flow<List<LocationEntity>>

    @Query("DELETE FROM user_locations WHERE userId = :userId AND recordedDate = :date")
    suspend fun clearLocationsByDate(userId: Int, date: String)

    @Query("DELETE FROM user_locations")
    suspend fun clearAllLocations()
}

@Database(
    entities = [UserEntity::class, EventEntity::class, LocationEntity::class],
    version = 3,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun appDao(): AppDao
}
