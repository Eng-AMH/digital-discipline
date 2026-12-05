package app.kerno.digitaldiscipline.di

import android.content.Context
import androidx.room.Room
import app.kerno.digitaldiscipline.data.local.KernoDatabase
import app.kerno.digitaldiscipline.data.local.PolicyCacheDao
import app.kerno.digitaldiscipline.data.local.UsageTrackingDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): KernoDatabase =
        Room.databaseBuilder(context, KernoDatabase::class.java, "kerno.db")
            // The cache is rebuilt from the server (policy) or re-queued, so a
            // schema bump during the MVP can safely drop and recreate it.
            .fallbackToDestructiveMigration()
            .build()

    @Provides
    fun providePolicyCacheDao(db: KernoDatabase): PolicyCacheDao = db.policyCacheDao()

    @Provides
    fun provideUsageTrackingDao(db: KernoDatabase): UsageTrackingDao = db.usageTrackingDao()
}
