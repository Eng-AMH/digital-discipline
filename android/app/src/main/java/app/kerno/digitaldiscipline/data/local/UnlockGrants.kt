package app.kerno.digitaldiscipline.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

/** Temporary "extra time" grants that came from a redeemed unlock token. */
interface UnlockGrants {
    suspend fun grant(packageName: String, untilEpochMillis: Long)
    suspend fun isGranted(packageName: String, nowEpochMillis: Long = System.currentTimeMillis()): Boolean
}

private val Context.unlockGrantStore: DataStore<Preferences> by preferencesDataStore(name = "unlock_grants")

@Singleton
class DataStoreUnlockGrants @Inject constructor(
    @ApplicationContext private val context: Context
) : UnlockGrants {

    private fun key(packageName: String) = longPreferencesKey("until_$packageName")

    override suspend fun grant(packageName: String, untilEpochMillis: Long) {
        context.unlockGrantStore.edit { it[key(packageName)] = untilEpochMillis }
    }

    override suspend fun isGranted(packageName: String, nowEpochMillis: Long): Boolean {
        val until = context.unlockGrantStore.data.first()[key(packageName)] ?: return false
        return until > nowEpochMillis
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class UnlockGrantsModule {
    @Binds
    @Singleton
    abstract fun bindUnlockGrants(impl: DataStoreUnlockGrants): UnlockGrants
}
