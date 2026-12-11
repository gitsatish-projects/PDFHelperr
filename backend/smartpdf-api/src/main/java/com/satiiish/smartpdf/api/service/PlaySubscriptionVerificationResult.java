package com.satiiish.smartpdf.api.service;

import com.satiiish.smartpdf.api.domain.EntitlementStatus;

public record PlaySubscriptionVerificationResult(
        String productId,
        String basePlanId,
        String orderId,
        EntitlementStatus status,
        String acknowledgementState,
        boolean autoRenewing,
        Long startTimeMillis,
        Long expiryTimeMillis
) {}
