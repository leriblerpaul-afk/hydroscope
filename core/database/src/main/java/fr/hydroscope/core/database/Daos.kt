package fr.hydroscope.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface StationDao {
    @Upsert
    suspend fun upsertAll(items: List<StationEntity>)

    @Query("SELECT COUNT(*) FROM stations")
    suspend fun count(): Int

    @Query("SELECT * FROM stations WHERE id = :id")
    suspend fun get(id: String): StationEntity?

    @Query("SELECT * FROM stations WHERE id IN (:ids)")
    suspend fun getAll(ids: List<String>): List<StationEntity>

    /** Pré-filtre SQL sur le mot le plus discriminant ; le filtrage fin est fait en Kotlin. */
    @Query(
        "SELECT * FROM stations WHERE searchText LIKE '%' || :token || '%' " +
            "ORDER BY (active IS NOT 0) DESC, label LIMIT :limit",
    )
    suspend fun searchCandidates(token: String, limit: Int): List<StationEntity>

    /** Stations d'un même cours d'eau (code Sandre), pour les voisines amont et aval. */
    @Query("SELECT * FROM stations WHERE riverCode = :riverCode")
    suspend fun onRiver(riverCode: String): List<StationEntity>

    @Query("SELECT * FROM stations WHERE latitude IS NOT NULL AND longitude IS NOT NULL AND latitude BETWEEN :south AND :north AND longitude BETWEEN :west AND :east LIMIT :limit")
    suspend fun inBox(south: Double, north: Double, west: Double, east: Double, limit: Int): List<StationEntity>

    /** Projection légère pour la carte nationale (≈ 6 500 stations géolocalisées). */
    @Query(
        "SELECT id, code, label, riverLabel, communeLabel, departmentCode, latitude, longitude, active FROM stations " +
            "WHERE latitude IS NOT NULL AND longitude IS NOT NULL",
    )
    suspend fun pins(): List<StationPinRow>
}

/** Ligne de [StationDao.pins]. */
data class StationPinRow(
    val id: String,
    val code: String,
    val label: String,
    val riverLabel: String?,
    val communeLabel: String?,
    val departmentCode: String?,
    val latitude: Double,
    val longitude: Double,
    val active: Boolean?,
)

@Dao
interface ObservationDao {
    @Upsert
    suspend fun upsertAll(items: List<ObservationEntity>)

    @Query(
        "SELECT * FROM observations WHERE provider = :provider AND stationCode = :station AND quantity = :quantity " +
            "AND aggregation = :aggregation AND timeEpochSec >= :fromSec ORDER BY timeEpochSec",
    )
    suspend fun series(provider: String, station: String, quantity: String, aggregation: String, fromSec: Long): List<ObservationEntity>

    @Query(
        "SELECT * FROM observations WHERE provider = :provider AND stationCode = :station AND quantity = :quantity " +
            "AND aggregation = :aggregation AND timeEpochSec BETWEEN :fromSec AND :toSec ORDER BY timeEpochSec",
    )
    suspend fun range(provider: String, station: String, quantity: String, aggregation: String, fromSec: Long, toSec: Long): List<ObservationEntity>

    @Query(
        "SELECT MIN(timeEpochSec) FROM observations WHERE provider = :provider AND stationCode = :station " +
            "AND quantity = :quantity AND aggregation = :aggregation",
    )
    suspend fun earliestTime(provider: String, station: String, quantity: String, aggregation: String): Long?

    @Query(
        "SELECT MAX(timeEpochSec) FROM observations WHERE provider = :provider AND stationCode = :station " +
            "AND quantity = :quantity AND aggregation = :aggregation",
    )
    suspend fun latestTime(provider: String, station: String, quantity: String, aggregation: String): Long?

    @Query(
        "SELECT * FROM observations WHERE provider = :provider AND stationCode = :station AND quantity = :quantity " +
            "AND aggregation = :aggregation ORDER BY timeEpochSec DESC LIMIT 1",
    )
    suspend fun latest(provider: String, station: String, quantity: String, aggregation: String): ObservationEntity?

    /** Purge des mesures instantanées anciennes des stations non favorites (archivage local maîtrisé). */
    @Query("DELETE FROM observations WHERE aggregation = 'INSTANTANEOUS' AND timeEpochSec < :beforeSec AND stationCode NOT IN (:keep)")
    suspend fun purgeInstantaneous(beforeSec: Long, keep: List<String>): Int

    @Query("SELECT COUNT(*) FROM observations")
    suspend fun count(): Int
}

@Dao
interface SiteDao {
    @Upsert
    suspend fun upsert(item: SiteEntity)

    @Query("SELECT * FROM sites WHERE code = :code")
    suspend fun get(code: String): SiteEntity?
}

@Dao
interface FavoriteDao {
    @Query("SELECT * FROM favorites ORDER BY position, addedAtEpochSec")
    fun observeAll(): Flow<List<FavoriteEntity>>

    @Query("SELECT * FROM favorites ORDER BY position, addedAtEpochSec")
    suspend fun all(): List<FavoriteEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE stationId = :id)")
    fun observeIsFavorite(id: String): Flow<Boolean>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(item: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE stationId = :id")
    suspend fun delete(id: String)

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM favorites")
    suspend fun nextPosition(): Int
}

@Dao
interface SyncStateDao {
    @Upsert
    suspend fun upsert(item: SyncStateEntity)

    @Query("SELECT * FROM sync_state WHERE `key` = :key")
    suspend fun get(key: String): SyncStateEntity?

    @Query("SELECT * FROM sync_state WHERE `key` = :key")
    fun observe(key: String): Flow<SyncStateEntity?>
}

@Dao
interface VigilanceDao {
    @Upsert
    suspend fun upsertAll(items: List<VigilanceEntity>)

    @Query("SELECT * FROM vigilance WHERE sectionCode = :code")
    suspend fun get(code: String): VigilanceEntity?

    @Query("SELECT * FROM vigilance WHERE level >= :minLevel ORDER BY level DESC, sectionLabel")
    suspend fun atLeast(minLevel: Int): List<VigilanceEntity>

    @Query("SELECT MAX(acquiredAtEpochSec) FROM vigilance")
    suspend fun lastAcquired(): Long?
}
