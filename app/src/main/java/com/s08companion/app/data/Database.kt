package com.s08companion.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.Flow
import javax.inject.Singleton

@Entity(tableName = "viajes")
data class TripEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startMs: Long,
    val endMs: Long,
    val distanceKm: Double,
    val evDistanceKm: Double,
    val fuelL: Double?,
    val startSoc: Double?,
    val endSoc: Double?,
    val maxSpeedKmh: Double,
    val demo: Boolean = false,
)

@Entity(tableName = "cargas")
data class ChargeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startMs: Long,
    val endMs: Long,
    val startSoc: Double?,
    val endSoc: Double?,
    /** kWh tomados de la red (medidos o estimados con el porcentaje de la batería). */
    val gridKwh: Double,
    val pricePerKwh: Double,
    val costDop: Double,
    val provider: String,
    /** "auto" si la detectó la app, "manual" si la anotó el usuario. */
    val source: String,
    val demo: Boolean = false,
)

@Dao
interface TripDao {
    @Query("SELECT * FROM viajes ORDER BY startMs DESC")
    fun all(): Flow<List<TripEntity>>

    @Query("SELECT COALESCE(SUM(distanceKm), 0) FROM viajes WHERE startMs >= :since AND demo = 0")
    suspend fun distanceSince(since: Long): Double

    @Insert
    suspend fun insert(trip: TripEntity): Long

    @Query("DELETE FROM viajes WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM viajes WHERE demo = 1")
    suspend fun deleteDemo()
}

@Dao
interface ChargeDao {
    @Query("SELECT * FROM cargas ORDER BY startMs DESC")
    fun all(): Flow<List<ChargeEntity>>

    @Insert
    suspend fun insert(charge: ChargeEntity): Long

    @Query("DELETE FROM cargas WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM cargas WHERE demo = 1")
    suspend fun deleteDemo()
}

@Database(entities = [TripEntity::class, ChargeEntity::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun trips(): TripDao
    abstract fun charges(): ChargeDao
}

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, "s08.db").build()

    @Provides
    fun trips(db: AppDatabase): TripDao = db.trips()

    @Provides
    fun charges(db: AppDatabase): ChargeDao = db.charges()
}
