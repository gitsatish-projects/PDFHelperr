package com.satiiish.smartpdf.data.local

import com.satiiish.smartpdf.core.database.*
import com.satiiish.smartpdf.core.datastore.AppPreferencesStore
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LocalDocumentDataSource @Inject constructor(
    private val recentDao: RecentDocumentDao,
    private val historyDao: OperationHistoryDao
) {
    fun observeRecentDocuments(): Flow<List<RecentDocumentEntity>> = recentDao.observeAllRecent()
    fun observeFavoriteDocuments(): Flow<List<RecentDocumentEntity>> = recentDao.observeFavorites()
    fun observeOperationHistory(): Flow<List<OperationHistoryEntity>> = historyDao.observeHistory()

    suspend fun upsertRecent(
        uriString: String,
        displayName: String,
        sizeBytes: Long,
        pageCount: Int,
        nowMillis: Long
    ) {
        val existing = recentDao.getByUri(uriString)
        recentDao.upsert(
            RecentDocumentEntity(
                uriString = uriString,
                displayName = displayName,
                sizeBytes = sizeBytes,
                pageCount = pageCount,
                lastOpenedMillis = nowMillis,
                isFavorite = existing?.isFavorite ?: false
            )
        )
    }

    suspend fun toggleFavorite(uriString: String) = recentDao.toggleFavorite(uriString)
    suspend fun removeRecent(uriString: String) = recentDao.deleteByUri(uriString)
    suspend fun insertOperation(entity: OperationHistoryEntity) = historyDao.insert(entity)
    suspend fun clearAllHistory() {
        recentDao.clearAll()
        historyDao.clearAll()
    }
}

@Singleton
class LocalEntitlementDataSource @Inject constructor(
    private val entitlementDao: EntitlementCacheDao,
    private val preferencesStore: AppPreferencesStore
) {
    fun observeCachedEntitlement(): Flow<EntitlementCacheEntity?> = entitlementDao.observeEntitlement()
    suspend fun saveCachedEntitlement(entity: EntitlementCacheEntity) = entitlementDao.upsert(entity)
    suspend fun clearEntitlement() = entitlementDao.clear()

    fun observeThemeMode(): Flow<String> = preferencesStore.themeMode
    suspend fun setThemeMode(mode: String) = preferencesStore.setThemeMode(mode)
    suspend fun getOrCreateInstallationId(): String = preferencesStore.getOrCreateInstallationId()

    fun observeAdsEnabled(): Flow<Boolean> = preferencesStore.adsEnabledConfig
    fun observeInterstitialCooldown(): Flow<Int> = preferencesStore.interstitialCooldownSeconds
    fun observePrivacyPolicyUrl(): Flow<String> = preferencesStore.privacyPolicyUrl
    fun observeSupportUrl(): Flow<String> = preferencesStore.supportUrl

    suspend fun updateRemoteConfig(
        adsEnabled: Boolean,
        interstitialCooldownSeconds: Int,
        privacyPolicyUrl: String,
        supportUrl: String
    ) = preferencesStore.updateRemoteConfig(
        adsEnabled = adsEnabled,
        interstitialCooldownSeconds = interstitialCooldownSeconds,
        privacyPolicyUrl = privacyPolicyUrl,
        supportUrl = supportUrl
    )
}
