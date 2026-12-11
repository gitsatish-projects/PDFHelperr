package com.satiiish.smartpdf.api.service;

public interface GooglePlayBillingGateway {
    PlaySubscriptionVerificationResult fetchAndAcknowledgeIfNeeded(
            String packageName,
            String expectedProductId,
            String purchaseToken
    );
}
