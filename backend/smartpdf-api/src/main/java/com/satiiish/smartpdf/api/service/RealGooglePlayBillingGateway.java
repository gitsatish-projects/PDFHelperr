package com.satiiish.smartpdf.api.service;

import com.google.api.client.googleapis.javanet.GoogleNetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;
import com.google.api.services.androidpublisher.AndroidPublisher;
import com.google.api.services.androidpublisher.AndroidPublisherScopes;
import com.google.api.services.androidpublisher.model.SubscriptionPurchaseLineItem;
import com.google.api.services.androidpublisher.model.SubscriptionPurchaseV2;
import com.google.api.services.androidpublisher.model.SubscriptionPurchasesAcknowledgeRequest;
import com.google.auth.http.HttpCredentialsAdapter;
import com.google.auth.oauth2.GoogleCredentials;
import com.satiiish.smartpdf.api.config.AppProperties;
import com.satiiish.smartpdf.api.domain.EntitlementStatus;
import com.satiiish.smartpdf.api.exception.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Instant;
import java.util.Collections;
import java.util.List;

@Service
public class RealGooglePlayBillingGateway implements GooglePlayBillingGateway {

    private static final Logger log = LoggerFactory.getLogger(RealGooglePlayBillingGateway.class);

    private final AppProperties properties;
    private volatile AndroidPublisher cachedPublisher;

    public RealGooglePlayBillingGateway(AppProperties properties) {
        this.properties = properties;
    }

    @Override
    public PlaySubscriptionVerificationResult fetchAndAcknowledgeIfNeeded(
            String packageName,
            String expectedProductId,
            String purchaseToken
    ) {
        AndroidPublisher publisher = getOrCreatePublisher();
        try {
            SubscriptionPurchaseV2 purchase = publisher.purchases()
                    .subscriptionsv2()
                    .get(packageName, purchaseToken)
                    .execute();

            List<SubscriptionPurchaseLineItem> lineItems = purchase.getLineItems();
            SubscriptionPurchaseLineItem primaryItem = (lineItems != null && !lineItems.isEmpty())
                    ? lineItems.get(0)
                    : null;

            String actualProductId = primaryItem != null && primaryItem.getProductId() != null
                    ? primaryItem.getProductId()
                    : expectedProductId;
            if (expectedProductId != null && !expectedProductId.isBlank()
                    && !expectedProductId.equals(actualProductId)) {
                throw new ApiException(
                        HttpStatus.BAD_REQUEST,
                        "PRODUCT_MISMATCH",
                        "Purchase token does not match expected subscription product"
                );
            }

            String basePlanId = properties.subscriptionBasePlanId();
            if (primaryItem != null && primaryItem.getOfferDetails() != null
                    && primaryItem.getOfferDetails().getBasePlanId() != null) {
                basePlanId = primaryItem.getOfferDetails().getBasePlanId();
            }

            boolean autoRenewing = primaryItem != null
                    && primaryItem.getAutoRenewingPlan() != null
                    && Boolean.TRUE.equals(primaryItem.getAutoRenewingPlan().getAutoRenewEnabled());

            Long startMillis = parseIsoMillis(purchase.getStartTime());
            Long expiryMillis = primaryItem != null ? parseIsoMillis(primaryItem.getExpiryTime()) : null;

            EntitlementStatus status = mapSubscriptionState(purchase.getSubscriptionState(), expiryMillis);
            String ackState = purchase.getAcknowledgementState() != null
                    ? purchase.getAcknowledgementState()
                    : "ACKNOWLEDGEMENT_STATE_UNSPECIFIED";

            if ("ACKNOWLEDGEMENT_STATE_PENDING".equals(ackState) && status.grantsPremium()) {
                log.info("Acknowledging pending Google Play subscription product={}", actualProductId);
                publisher.purchases().subscriptions().acknowledge(
                        packageName,
                        actualProductId,
                        purchaseToken,
                        new SubscriptionPurchasesAcknowledgeRequest()
                                .setDeveloperPayload("verified_by_smartpdf_api")
                ).execute();
                ackState = "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED";
            }

            String latestOrderId = primaryItem != null ? primaryItem.getLatestSuccessfulOrderId() : null;

            return new PlaySubscriptionVerificationResult(
                    actualProductId,
                    basePlanId,
                    latestOrderId,
                    status,
                    ackState,
                    autoRenewing,
                    startMillis,
                    expiryMillis
            );
        } catch (ApiException ex) {
            throw ex;
        } catch (IOException ex) {
            log.error("Google Play Developer API verification failed", ex);
            throw new ApiException(
                    HttpStatus.BAD_GATEWAY,
                    "GOOGLE_PLAY_API_ERROR",
                    "Unable to verify subscription with Google Play Developer API",
                    ex
            );
        }
    }

    private AndroidPublisher getOrCreatePublisher() {
        if (cachedPublisher != null) {
            return cachedPublisher;
        }
        synchronized (this) {
            if (cachedPublisher != null) {
                return cachedPublisher;
            }
            GoogleCredentials credentials = loadCredentials();
            try {
                cachedPublisher = new AndroidPublisher.Builder(
                        GoogleNetHttpTransport.newTrustedTransport(),
                        GsonFactory.getDefaultInstance(),
                        new HttpCredentialsAdapter(credentials)
                )
                        .setApplicationName("PDFHelperr-Backend")
                        .build();
                return cachedPublisher;
            } catch (GeneralSecurityException | IOException e) {
                throw new ApiException(
                        HttpStatus.INTERNAL_SERVER_ERROR,
                        "GOOGLE_PLAY_CLIENT_INIT_FAILED",
                        "Failed to initialize Google Play Developer API client",
                        e
                );
            }
        }
    }

    private GoogleCredentials loadCredentials() {
        AppProperties.GooglePlay gp = properties.googlePlay();
        try {
            if (gp != null && gp.serviceAccountJson() != null && !gp.serviceAccountJson().isBlank()) {
                try (InputStream is = new ByteArrayInputStream(gp.serviceAccountJson().getBytes(StandardCharsets.UTF_8))) {
                    return GoogleCredentials.fromStream(is)
                            .createScoped(Collections.singletonList(AndroidPublisherScopes.ANDROIDPUBLISHER));
                }
            }
            if (gp != null && gp.serviceAccountPath() != null && !gp.serviceAccountPath().isBlank()) {
                try (InputStream is = new FileInputStream(gp.serviceAccountPath())) {
                    return GoogleCredentials.fromStream(is)
                            .createScoped(Collections.singletonList(AndroidPublisherScopes.ANDROIDPUBLISHER));
                }
            }
        } catch (IOException e) {
            throw new ApiException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "GOOGLE_PLAY_CREDENTIALS_INVALID",
                    "Failed to read Google Play service account credentials",
                    e
            );
        }
        throw new ApiException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "GOOGLE_PLAY_CREDENTIALS_NOT_CONFIGURED",
                "Google Play Developer API service account credentials are not configured on the server"
        );
    }

    static EntitlementStatus mapSubscriptionState(String playState, Long expiryMillis) {
        if (playState == null) {
            return EntitlementStatus.NONE;
        }
        EntitlementStatus mapped = switch (playState) {
            case "SUBSCRIPTION_STATE_ACTIVE" -> EntitlementStatus.ACTIVE;
            case "SUBSCRIPTION_STATE_IN_GRACE_PERIOD" -> EntitlementStatus.IN_GRACE_PERIOD;
            case "SUBSCRIPTION_STATE_ON_HOLD" -> EntitlementStatus.ON_HOLD;
            case "SUBSCRIPTION_STATE_PAUSED" -> EntitlementStatus.PAUSED;
            case "SUBSCRIPTION_STATE_CANCELED" -> EntitlementStatus.CANCELED;
            case "SUBSCRIPTION_STATE_EXPIRED" -> EntitlementStatus.EXPIRED;
            default -> EntitlementStatus.NONE;
        };
        if (mapped.grantsPremium() && expiryMillis != null && expiryMillis <= Instant.now().toEpochMilli()) {
            return EntitlementStatus.EXPIRED;
        }
        return mapped;
    }

    private static Long parseIsoMillis(String isoTimestamp) {
        if (isoTimestamp == null || isoTimestamp.isBlank()) {
            return null;
        }
        return Instant.parse(isoTimestamp).toEpochMilli();
    }
}
