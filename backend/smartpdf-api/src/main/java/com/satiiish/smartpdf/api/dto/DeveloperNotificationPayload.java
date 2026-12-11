package com.satiiish.smartpdf.api.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record DeveloperNotificationPayload(
        String version,
        String packageName,
        Long eventTimeMillis,
        SubscriptionNotification subscriptionNotification,
        TestNotification testNotification
) {
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SubscriptionNotification(
            String version,
            Integer notificationType,
            String purchaseToken,
            String subscriptionId
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record TestNotification(
            String version
    ) {}
}
