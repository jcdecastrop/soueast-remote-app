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
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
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
    /** kWh medidos con voltaje × corriente de la batería AV (null si no había señales). */
    val energyKwh: Double? = null,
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

/** Foto de los DID que respondieron, con una etiqueta (andando, cargando, apagado...). */
@Entity(tableName = "fotos")
data class SnapshotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val label: String,
    val timeMs: Long,
)

@Entity(tableName = "foto_valores", primaryKeys = ["snapshotId", "module", "did"])
data class SnapshotValueEntity(
    val snapshotId: Long,
    val module: String,
    val did: Int,
    /** Bytes después del DID, en hexadecimal sin espacios. */
    val hex: String,
)

/** Señal de la batería AV u otro dato propio: un DID de un módulo y la fórmula que lo convierte. */
@Entity(tableName = "senales")
data class SignalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val unit: String,
    val module: String,
    val did: Int,
    val formula: String,
    /** Papel que cumple para los cálculos: "soc", "voltage", "current", "temp", "soh" o vacío. */
    val role: String = "",
    val demo: Boolean = false,
)

@Dao
interface DiscoveryDao {
    @Query("SELECT * FROM fotos ORDER BY timeMs")
    fun snapshots(): Flow<List<SnapshotEntity>>

    @Query("SELECT * FROM foto_valores")
    fun values(): Flow<List<SnapshotValueEntity>>

    @Insert
    suspend fun insertSnapshot(s: SnapshotEntity): Long

    @Insert
    suspend fun insertValues(v: List<SnapshotValueEntity>)

    @Query("DELETE FROM fotos WHERE id = :id")
    suspend fun deleteSnapshotRow(id: Long)

    @Query("DELETE FROM foto_valores WHERE snapshotId = :id")
    suspend fun deleteSnapshotValues(id: Long)

    @Query("SELECT * FROM senales ORDER BY id")
    fun signals(): Flow<List<SignalEntity>>

    @Insert
    suspend fun insertSignal(s: SignalEntity): Long

    @Query("DELETE FROM senales WHERE id = :id")
    suspend fun deleteSignal(id: Long)

    @Query("DELETE FROM senales WHERE demo = 1")
    suspend fun deleteDemoSignals()
}

@Database(
    entities = [TripEntity::class, ChargeEntity::class, SnapshotEntity::class, SnapshotValueEntity::class, SignalEntity::class],
    version = 2,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun trips(): TripDao
    abstract fun charges(): ChargeDao
    abstract fun discovery(): DiscoveryDao
}

/** Versión 2: agrega fotos de DIDs y señales propias, sin tocar viajes ni cargas. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `fotos` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `label` TEXT NOT NULL, `timeMs` INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `foto_valores` (`snapshotId` INTEGER NOT NULL, `module` TEXT NOT NULL, `did` INTEGER NOT NULL, `hex` TEXT NOT NULL, PRIMARY KEY(`snapshotId`, `module`, `did`))")
        db.execSQL("ALTER TABLE `viajes` ADD COLUMN `energyKwh` REAL")
        db.execSQL("CREATE TABLE IF NOT EXISTS `senales` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `unit` TEXT NOT NULL, `module` TEXT NOT NULL, `did` INTEGER NOT NULL, `formula` TEXT NOT NULL, `role` TEXT NOT NULL, `demo` INTEGER NOT NULL)")
    }
}

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, "s08.db").addMigrations(MIGRATION_1_2).build()

    @Provides
    fun trips(db: AppDatabase): TripDao = db.trips()

    @Provides
    fun charges(db: AppDatabase): ChargeDao = db.charges()

    @Provides
    fun discovery(db: AppDatabase): DiscoveryDao = db.discovery()
}
