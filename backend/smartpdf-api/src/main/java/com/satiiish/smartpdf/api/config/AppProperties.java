package com.satiiish.smartpdf.api.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "smartpdf")
public record AppProperties(
        String packageName,
        String subscriptionProductId,
        String subscriptionBasePlanId,
        String privacyPolicyUrl,
        String supportUrl,
        String supportEmail,
        Security security,
        GooglePlay googlePlay
) {
    public record Security(
            String clientHmacSecret,
            long signatureMaxSkewSeconds,
            boolean enforceRequestSignature,
            String rtdnVerificationToken
    ) {}

    public record GooglePlay(
            String serviceAccountPath,
            String serviceAccountJson
    ) {}
}
