package com.satiiish.smartpdf.api.dto;

public record AppConfigResponse(
        String packageName,
        int minSupportedVersionCode,
        int latestVersionCode,
        String subscriptionProductId,
        String subscriptionBasePlanId,
        boolean adsEnabled,
        int interstitialCooldownSeconds,
        String privacyPolicyUrl,
        String supportUrl,
        String supportEmail,
        long serverTimeEpochMillis
) {}
