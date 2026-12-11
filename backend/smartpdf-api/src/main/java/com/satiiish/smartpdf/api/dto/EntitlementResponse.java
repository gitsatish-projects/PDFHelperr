package com.satiiish.smartpdf.api.dto;

import com.satiiish.smartpdf.api.domain.EntitlementStatus;

public record EntitlementResponse(
        String installationId,
        boolean isPremium,
        EntitlementStatus status,
        String productId,
        String basePlanId,
        boolean autoRenewing,
        Long expiryTimeMillis,
        long verifiedAtMillis,
        long serverTimeMillis
) {}
