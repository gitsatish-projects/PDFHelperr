package com.satiiish.smartpdf.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Database(
    entities = [
        RecentDocumentEntity::class,
        OperationHistoryEntity::class,
        EntitlementCacheEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class SmartPdfDatabase : RoomDatabase() {
    abstract fun recentDocumentDao(): RecentDocumentDao
    abstract fun operationHistoryDao(): OperationHistoryDao
    abstract fun entitlementCacheDao(): EntitlementCacheDao
}

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): SmartPdfDatabase {
        return Room.databaseBuilder(
            context,
            SmartPdfDatabase::class.java,
            "pdfhelperr.db"
        )
            .fallbackToDestructiveMigrationOnDowngrade()
            .build()
    }

    @Provides
    fun provideRecentDocumentDao(db: SmartPdfDatabase): RecentDocumentDao = db.recentDocumentDao()

    @Provides
    fun provideOperationHistoryDao(db: SmartPdfDatabase): OperationHistoryDao = db.operationHistoryDao()

    @Provides
    fun provideEntitlementCacheDao(db: SmartPdfDatabase): EntitlementCacheDao = db.entitlementCacheDao()
}
