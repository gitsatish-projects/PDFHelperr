package com.satiiish.smartpdf.domain.entitlement

import com.satiiish.smartpdf.domain.model.EntitlementState
import com.satiiish.smartpdf.domain.model.EntitlementStatus
import javax.inject.Inject

/**
 * Evaluates cached and backend-verified subscription entitlements.
 * Never trusts client-side billing callbacks without backend verification;
 * allows bounded offline grace window only for previously verified entitlements
 * whose expiry timestamp has not yet elapsed.
 */
class EntitlementEvaluator @Inject constructor() {

    fun evaluateEffectiveEntitlement(
        cached: EntitlementState,
        nowMillis: Long = System.currentTimeMillis(),
        maxOfflineCacheStalenessMillis: Long = DEFAULT_OFFLINE_CACHE_MAX_AGE_MILLIS
    ): EntitlementState {
        if (!cached.status.grantsAccess) {
            return cached.copy(isPremium = false, isOfflineGraceActive = false)
        }
        val expiry = cached.expiryTimeMillis
        if (expiry != null && expiry <= nowMillis) {
            return cached.copy(
                isPremium = false,
                status = EntitlementStatus.EXPIRED,
                isOfflineGraceActive = false
            )
        }
        val lastVerified = cached.lastVerifiedAtMillis
        if (lastVerified <= 0L) {
            return cached.copy(isPremium = false, isOfflineGraceActive = false)
        }
        val age = (nowMillis - lastVerified).coerceAtLeast(0L)
        if (age > maxOfflineCacheStalenessMillis) {
            return cached.copy(
                isPremium = false,
                isOfflineGraceActive = false
            )
        }
        val offlineGrace = age > ONLINE_REVALIDATION_RECOMMENDED_MILLIS
        return cached.copy(
            isPremium = true,
            isOfflineGraceActive = offlineGrace
        )
    }

    fun shouldShowAds(entitlement: EntitlementState, remoteAdsEnabled: Boolean): Boolean {
        return remoteAdsEnabled && !entitlement.isPremium
    }

    companion object {
        const val ONLINE_REVALIDATION_RECOMMENDED_MILLIS = 24L * 60L * 60L * 1000L // 24 hours
        const val DEFAULT_OFFLINE_CACHE_MAX_AGE_MILLIS = 7L * 24L * 60L * 60L * 1000L // 7 days
    }
}
