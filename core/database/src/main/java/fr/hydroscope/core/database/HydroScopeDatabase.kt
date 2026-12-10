package fr.hydroscope.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Base locale d'HydroScope (nouvelle base, indépendante de Débits Doubs-Loue).
 * Toute évolution de schéma passe par une migration explicite (schémas exportés dans schemas/).
 */
@Database(
    entities = [
        StationEntity::class,
        ObservationEntity::class,
        SiteEntity::class,
        FavoriteEntity::class,
        SyncStateEntity::class,
        VigilanceEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class HydroScopeDatabase : RoomDatabase() {
    abstract fun stations(): StationDao
    abstract fun observations(): ObservationDao
    abstract fun sites(): SiteDao
    abstract fun favorites(): FavoriteDao
    abstract fun syncState(): SyncStateDao
    abstract fun vigilance(): VigilanceDao

    companion object {
        const val NAME = "hydroscope.db"

        fun build(context: Context): HydroScopeDatabase =
            Room.databaseBuilder(context.applicationContext, HydroScopeDatabase::class.java, NAME).build()
    }
}
