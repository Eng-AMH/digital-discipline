package app.kerno.digitaldiscipline.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

/**
 * The Room database that backs the offline policy cache and the usage-session
 * queue. The DAO interfaces existed but nothing created the database or
 * provided the DAOs, so the Hilt graph could not be built (see DatabaseModule).
 */
@Database(
    entities = [CachedPolicyEntity::class, UsageSessionEntity::class],
    version = 1,
    exportSchema = false
)
abstract class KernoDatabase : RoomDatabase() {
    abstract fun policyCacheDao(): PolicyCacheDao
    abstract fun usageTrackingDao(): UsageTrackingDao
}
