package com.satiiish.smartpdf.api.domain;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "subscription_entitlements")
public class SubscriptionEntitlementEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "installation_id", nullable = false)
    private String installationId;

    @Column(name = "package_name", nullable = false)
    private String packageName;

    @Column(name = "product_id", nullable = false)
    private String productId;

    @Column(name = "base_plan_id", nullable = false)
    private String basePlanId;

    @Column(name = "purchase_token", nullable = false, unique = true)
    private String purchaseToken;

    @Column(name = "order_id")
    private String orderId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private EntitlementStatus status;

    @Column(name = "acknowledgement_state", nullable = false)
    private String acknowledgementState;

    @Column(name = "auto_renewing", nullable = false)
    private boolean autoRenewing;

    @Column(name = "start_time_millis")
    private Long startTimeMillis;

    @Column(name = "expiry_time_millis")
    private Long expiryTimeMillis;

    @Column(name = "last_verified_at", nullable = false)
    private Instant lastVerifiedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public Long getId() { return id; }
    public String getInstallationId() { return installationId; }
    public void setInstallationId(String installationId) { this.installationId = installationId; }
    public String getPackageName() { return packageName; }
    public void setPackageName(String packageName) { this.packageName = packageName; }
    public String getProductId() { return productId; }
    public void setProductId(String productId) { this.productId = productId; }
    public String getBasePlanId() { return basePlanId; }
    public void setBasePlanId(String basePlanId) { this.basePlanId = basePlanId; }
    public String getPurchaseToken() { return purchaseToken; }
    public void setPurchaseToken(String purchaseToken) { this.purchaseToken = purchaseToken; }
    public String getOrderId() { return orderId; }
    public void setOrderId(String orderId) { this.orderId = orderId; }
    public EntitlementStatus getStatus() { return status; }
    public void setStatus(EntitlementStatus status) { this.status = status; }
    public String getAcknowledgementState() { return acknowledgementState; }
    public void setAcknowledgementState(String acknowledgementState) { this.acknowledgementState = acknowledgementState; }
    public boolean isAutoRenewing() { return autoRenewing; }
    public void setAutoRenewing(boolean autoRenewing) { this.autoRenewing = autoRenewing; }
    public Long getStartTimeMillis() { return startTimeMillis; }
    public void setStartTimeMillis(Long startTimeMillis) { this.startTimeMillis = startTimeMillis; }
    public Long getExpiryTimeMillis() { return expiryTimeMillis; }
    public void setExpiryTimeMillis(Long expiryTimeMillis) { this.expiryTimeMillis = expiryTimeMillis; }
    public Instant getLastVerifiedAt() { return lastVerifiedAt; }
    public void setLastVerifiedAt(Instant lastVerifiedAt) { this.lastVerifiedAt = lastVerifiedAt; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
