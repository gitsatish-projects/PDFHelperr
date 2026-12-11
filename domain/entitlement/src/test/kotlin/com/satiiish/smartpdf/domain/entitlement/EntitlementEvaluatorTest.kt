package com.satiiish.smartpdf.domain.entitlement

import com.satiiish.smartpdf.domain.model.EntitlementState
import com.satiiish.smartpdf.domain.model.EntitlementStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EntitlementEvaluatorTest {

    private val evaluator = EntitlementEvaluator()

    @Test
    fun `grants premium when active and verified recently before expiry`() {
        val now = 1_700_000_000_000L
        val state = EntitlementState(
            isPremium = false,
            status = EntitlementStatus.ACTIVE,
            expiryTimeMillis = now + 86_400_000L,
            lastVerifiedAtMillis = now - 60_000L
        )
        val effective = evaluator.evaluateEffectiveEntitlement(state, nowMillis = now)
        assertTrue(effective.isPremium)
        assertFalse(effective.isOfflineGraceActive)
    }

    @Test
    fun `marks expired when expiry time has passed`() {
        val now = 1_700_000_000_000L
        val state = EntitlementState(
            isPremium = true,
            status = EntitlementStatus.ACTIVE,
            expiryTimeMillis = now - 1_000L,
            lastVerifiedAtMillis = now - 60_000L
        )
        val effective = evaluator.evaluateEffectiveEntitlement(state, nowMillis = now)
        assertFalse(effective.isPremium)
        assertEquals(EntitlementStatus.EXPIRED, effective.status)
    }

    @Test
    fun `revokes offline premium when cache exceeds max staleness`() {
        val now = 1_700_000_000_000L
        val stale = now - EntitlementEvaluator.DEFAULT_OFFLINE_CACHE_MAX_AGE_MILLIS - 10_000L
        val state = EntitlementState(
            isPremium = true,
            status = EntitlementStatus.ACTIVE,
            expiryTimeMillis = now + 10L * 86_400_000L,
            lastVerifiedAtMillis = stale
        )
        val effective = evaluator.evaluateEffectiveEntitlement(state, nowMillis = now)
        assertFalse(effective.isPremium)
    }

    @Test
    fun `allows bounded offline grace between 24h and 7d`() {
        val now = 1_700_000_000_000L
        val twoDaysAgo = now - 2L * 86_400_000L
        val state = EntitlementState(
            isPremium = false,
            status = EntitlementStatus.ACTIVE,
            expiryTimeMillis = now + 10L * 86_400_000L,
            lastVerifiedAtMillis = twoDaysAgo
        )
        val effective = evaluator.evaluateEffectiveEntitlement(state, nowMillis = now)
        assertTrue(effective.isPremium)
        assertTrue(effective.isOfflineGraceActive)
    }
}
