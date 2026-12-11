package com.satiiish.smartpdf.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface RecentDocumentDao {
    @Query("SELECT * FROM recent_documents ORDER BY lastOpenedMillis DESC")
    fun observeAllRecent(): Flow<List<RecentDocumentEntity>>

    @Query("SELECT * FROM recent_documents WHERE isFavorite = 1 ORDER BY lastOpenedMillis DESC")
    fun observeFavorites(): Flow<List<RecentDocumentEntity>>

    @Query("SELECT * FROM recent_documents WHERE uriString = :uriString LIMIT 1")
    suspend fun getByUri(uriString: String): RecentDocumentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: RecentDocumentEntity)

    @Query("UPDATE recent_documents SET isFavorite = NOT isFavorite WHERE uriString = :uriString")
    suspend fun toggleFavorite(uriString: String)

    @Query("DELETE FROM recent_documents WHERE uriString = :uriString")
    suspend fun deleteByUri(uriString: String)

    @Query("DELETE FROM recent_documents")
    suspend fun clearAll()
}

@Dao
interface OperationHistoryDao {
    @Query("SELECT * FROM operation_history ORDER BY createdAtMillis DESC LIMIT 100")
    fun observeHistory(): Flow<List<OperationHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: OperationHistoryEntity)

    @Query("DELETE FROM operation_history")
    suspend fun clearAll()
}

@Dao
interface EntitlementCacheDao {
    @Query("SELECT * FROM entitlement_cache WHERE id = 1")
    fun observeEntitlement(): Flow<EntitlementCacheEntity?>

    @Query("SELECT * FROM entitlement_cache WHERE id = 1")
    suspend fun getEntitlement(): EntitlementCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: EntitlementCacheEntity)

    @Query("DELETE FROM entitlement_cache")
    suspend fun clear()
}
