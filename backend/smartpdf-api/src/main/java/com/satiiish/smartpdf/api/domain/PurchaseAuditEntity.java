package com.satiiish.smartpdf.api.domain;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "purchase_audit_logs")
public class PurchaseAuditEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "installation_id", nullable = false)
    private String installationId;

    @Column(name = "purchase_token_hash", nullable = false)
    private String purchaseTokenHash;

    @Column(name = "product_id", nullable = false)
    private String productId;

    @Column(name = "action", nullable = false)
    private String action;

    @Column(name = "verification_outcome", nullable = false)
    private String verificationOutcome;

    @Column(name = "details")
    private String details;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public Long getId() { return id; }
    public void setInstallationId(String installationId) { this.installationId = installationId; }
    public void setPurchaseTokenHash(String purchaseTokenHash) { this.purchaseTokenHash = purchaseTokenHash; }
    public void setProductId(String productId) { this.productId = productId; }
    public void setAction(String action) { this.action = action; }
    public void setVerificationOutcome(String verificationOutcome) { this.verificationOutcome = verificationOutcome; }
    public void setDetails(String details) { this.details = details; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
