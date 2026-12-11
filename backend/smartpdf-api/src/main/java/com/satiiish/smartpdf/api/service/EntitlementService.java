package com.satiiish.smartpdf.api.service;

import com.satiiish.smartpdf.api.config.AppProperties;
import com.satiiish.smartpdf.api.domain.EntitlementStatus;
import com.satiiish.smartpdf.api.domain.PurchaseAuditEntity;
import com.satiiish.smartpdf.api.domain.SubscriptionEntitlementEntity;
import com.satiiish.smartpdf.api.dto.EntitlementResponse;
import com.satiiish.smartpdf.api.dto.RestoreSubscriptionsRequest;
import com.satiiish.smartpdf.api.dto.VerifySubscriptionRequest;
import com.satiiish.smartpdf.api.exception.ApiException;
import com.satiiish.smartpdf.api.repository.PurchaseAuditRepository;
import com.satiiish.smartpdf.api.repository.SubscriptionEntitlementRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
public class EntitlementService {

    private static final Logger log = LoggerFactory.getLogger(EntitlementService.class);

    private final GooglePlayBillingGateway billingGateway;
    private final SubscriptionEntitlementRepository entitlementRepository;
    private final PurchaseAuditRepository auditRepository;
    private final AppProperties properties;

    public EntitlementService(
            GooglePlayBillingGateway billingGateway,
            SubscriptionEntitlementRepository entitlementRepository,
            PurchaseAuditRepository auditRepository,
            AppProperties properties
    ) {
        this.billingGateway = billingGateway;
        this.entitlementRepository = entitlementRepository;
        this.auditRepository = auditRepository;
        this.properties = properties;
    }

    @Transactional
    public EntitlementResponse verifyAndGrant(VerifySubscriptionRequest request) {
        validatePackageAndProduct(request.packageName(), request.productId());

        PlaySubscriptionVerificationResult verified = billingGateway.fetchAndAcknowledgeIfNeeded(
                request.packageName(),
                request.productId(),
                request.purchaseToken()
        );

        SubscriptionEntitlementEntity entity = upsertEntitlement(
                request.installationId(),
                request.packageName(),
                request.purchaseToken(),
                verified
        );
        recordAudit(
                request.installationId(),
                request.purchaseToken(),
                verified.productId(),
                "VERIFY",
                verified.status().name(),
                "orderId=" + verified.orderId()
        );
        log.info("Verified subscription installationId={} status={} product={}",
                request.installationId(), verified.status(), verified.productId());
        return toResponse(request.installationId(), entity);
    }

    @Transactional
    public EntitlementResponse restorePurchases(RestoreSubscriptionsRequest request) {
        if (!properties.packageName().equals(request.packageName())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PACKAGE", "Unsupported packageName");
        }

        SubscriptionEntitlementEntity bestActive = null;
        for (RestoreSubscriptionsRequest.PurchaseItem item : request.purchases()) {
            if (!properties.subscriptionProductId().equals(item.productId())) {
                continue;
            }
            PlaySubscriptionVerificationResult verified = billingGateway.fetchAndAcknowledgeIfNeeded(
                    request.packageName(),
                    item.productId(),
                    item.purchaseToken()
            );
            SubscriptionEntitlementEntity updated = upsertEntitlement(
                    request.installationId(),
                    request.packageName(),
                    item.purchaseToken(),
                    verified
            );
            recordAudit(
                    request.installationId(),
                    item.purchaseToken(),
                    verified.productId(),
                    "RESTORE",
                    verified.status().name(),
                    "Restored via Google Play purchase token"
            );
            if (isEffectivePremium(updated)) {
                if (bestActive == null || safeExpiry(updated) > safeExpiry(bestActive)) {
                    bestActive = updated;
                }
            }
        }

        if (bestActive != null) {
            return toResponse(request.installationId(), bestActive);
        }
        return getEntitlements(request.installationId());
    }

    @Transactional(readOnly = true)
    public EntitlementResponse getEntitlements(String installationId) {
        List<SubscriptionEntitlementEntity> entries =
                entitlementRepository.findByInstallationIdOrderByUpdatedAtDesc(installationId);

        for (SubscriptionEntitlementEntity entry : entries) {
            if (isEffectivePremium(entry)) {
                return toResponse(installationId, entry);
            }
        }

        if (!entries.isEmpty()) {
            return toResponse(installationId, entries.get(0));
        }

        long now = Instant.now().toEpochMilli();
        return new EntitlementResponse(
                installationId,
                false,
                EntitlementStatus.NONE,
                properties.subscriptionProductId(),
                properties.subscriptionBasePlanId(),
                false,
                null,
                now,
                now
        );
    }

    @Transactional
    public void refreshByPurchaseToken(String packageName, String productId, String purchaseToken) {
        PlaySubscriptionVerificationResult verified = billingGateway.fetchAndAcknowledgeIfNeeded(
                packageName,
                productId,
                purchaseToken
        );
        SubscriptionEntitlementEntity existing = entitlementRepository.findByPurchaseToken(purchaseToken)
                .orElse(null);
        if (existing == null) {
            log.info("RTDN refresh for unknown installation purchaseTokenHash={}; skipping insert until app syncs",
                    TokenHashUtil.sha256(purchaseToken));
            return;
        }
        applyVerification(existing, existing.getInstallationId(), packageName, purchaseToken, verified);
        entitlementRepository.save(existing);
        recordAudit(
                existing.getInstallationId(),
                purchaseToken,
                verified.productId(),
                "RTDN_REFRESH",
                verified.status().name(),
                "Fresh status fetched from Google Play Developer API"
        );
    }

    private SubscriptionEntitlementEntity upsertEntitlement(
            String installationId,
            String packageName,
            String purchaseToken,
            PlaySubscriptionVerificationResult verified
    ) {
        SubscriptionEntitlementEntity entity = entitlementRepository.findByPurchaseToken(purchaseToken)
                .orElseGet(SubscriptionEntitlementEntity::new);
        applyVerification(entity, installationId, packageName, purchaseToken, verified);
        return entitlementRepository.save(entity);
    }

    private void applyVerification(
            SubscriptionEntitlementEntity entity,
            String installationId,
            String packageName,
            String purchaseToken,
            PlaySubscriptionVerificationResult verified
    ) {
        Instant now = Instant.now();
        if (entity.getCreatedAt() == null) {
            entity.setCreatedAt(now);
        }
        entity.setInstallationId(installationId);
        entity.setPackageName(packageName);
        entity.setProductId(verified.productId());
        entity.setBasePlanId(verified.basePlanId());
        entity.setPurchaseToken(purchaseToken);
        entity.setOrderId(verified.orderId());
        entity.setStatus(verified.status());
        entity.setAcknowledgementState(verified.acknowledgementState());
        entity.setAutoRenewing(verified.autoRenewing());
        entity.setStartTimeMillis(verified.startTimeMillis());
        entity.setExpiryTimeMillis(verified.expiryTimeMillis());
        entity.setLastVerifiedAt(now);
        entity.setUpdatedAt(now);
    }

    private void recordAudit(
            String installationId,
            String purchaseToken,
            String productId,
            String action,
            String outcome,
            String details
    ) {
        PurchaseAuditEntity audit = new PurchaseAuditEntity();
        audit.setInstallationId(installationId);
        audit.setPurchaseTokenHash(TokenHashUtil.sha256(purchaseToken));
        audit.setProductId(productId);
        audit.setAction(action);
        audit.setVerificationOutcome(outcome);
        audit.setDetails(details);
        audit.setCreatedAt(Instant.now());
        auditRepository.save(audit);
    }

    private void validatePackageAndProduct(String packageName, String productId) {
        if (!properties.packageName().equals(packageName)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PACKAGE", "Package name mismatch");
        }
        if (!properties.subscriptionProductId().equals(productId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PRODUCT", "Unsupported subscription productId");
        }
    }

    private boolean isEffectivePremium(SubscriptionEntitlementEntity entity) {
        if (!entity.getStatus().grantsPremium()) {
            return false;
        }
        Long expiry = entity.getExpiryTimeMillis();
        return expiry == null || expiry > Instant.now().toEpochMilli();
    }

    private long safeExpiry(SubscriptionEntitlementEntity entity) {
        return entity.getExpiryTimeMillis() != null ? entity.getExpiryTimeMillis() : 0L;
    }

    private EntitlementResponse toResponse(String installationId, SubscriptionEntitlementEntity entity) {
        long now = Instant.now().toEpochMilli();
        boolean active = isEffectivePremium(entity);
        EntitlementStatus effectiveStatus = (!active && entity.getStatus().grantsPremium())
                ? EntitlementStatus.EXPIRED
                : entity.getStatus();
        return new EntitlementResponse(
                installationId,
                active,
                effectiveStatus,
                entity.getProductId(),
                entity.getBasePlanId(),
                entity.isAutoRenewing(),
                entity.getExpiryTimeMillis(),
                entity.getLastVerifiedAt().toEpochMilli(),
                now
        );
    }
}
