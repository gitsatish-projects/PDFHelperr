package com.satiiish.smartpdf.core.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "recent_documents")
data class RecentDocumentEntity(
    @PrimaryKey val uriString: String,
    val displayName: String,
    val sizeBytes: Long,
    val pageCount: Int,
    val lastOpenedMillis: Long,
    val isFavorite: Boolean
)

@Entity(tableName = "operation_history")
data class OperationHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val toolType: String,
    val outputUriString: String,
    val outputDisplayName: String,
    val summary: String,
    val createdAtMillis: Long
)

@Entity(tableName = "entitlement_cache")
data class EntitlementCacheEntity(
    @PrimaryKey val id: Int = 1,
    val status: String,
    val productId: String,
    val basePlanId: String,
    val autoRenewing: Boolean,
    val expiryTimeMillis: Long?,
    val lastVerifiedAtMillis: Long
)
