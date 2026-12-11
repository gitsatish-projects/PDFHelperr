package com.satiiish.smartpdf.api.domain;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "rtdn_events")
public class RtdnEventEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "pubsub_message_id", nullable = false, unique = true)
    private String pubsubMessageId;

    @Column(name = "package_name", nullable = false)
    private String packageName;

    @Column(name = "notification_type")
    private Integer notificationType;

    @Column(name = "subscription_id")
    private String subscriptionId;

    @Column(name = "purchase_token_hash")
    private String purchaseTokenHash;

    @Column(name = "event_time_millis")
    private Long eventTimeMillis;

    @Column(name = "processing_status", nullable = false)
    private String processingStatus;

    @Column(name = "error_message")
    private String errorMessage;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;

    @Column(name = "processed_at")
    private Instant processedAt;

    public Long getId() { return id; }
    public String getPubsubMessageId() { return pubsubMessageId; }
    public void setPubsubMessageId(String pubsubMessageId) { this.pubsubMessageId = pubsubMessageId; }
    public String getPackageName() { return packageName; }
    public void setPackageName(String packageName) { this.packageName = packageName; }
    public Integer getNotificationType() { return notificationType; }
    public void setNotificationType(Integer notificationType) { this.notificationType = notificationType; }
    public String getSubscriptionId() { return subscriptionId; }
    public void setSubscriptionId(String subscriptionId) { this.subscriptionId = subscriptionId; }
    public String getPurchaseTokenHash() { return purchaseTokenHash; }
    public void setPurchaseTokenHash(String purchaseTokenHash) { this.purchaseTokenHash = purchaseTokenHash; }
    public Long getEventTimeMillis() { return eventTimeMillis; }
    public void setEventTimeMillis(Long eventTimeMillis) { this.eventTimeMillis = eventTimeMillis; }
    public String getProcessingStatus() { return processingStatus; }
    public void setProcessingStatus(String processingStatus) { this.processingStatus = processingStatus; }
    public String getErrorMessage() { return errorMessage; }
    public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
    public Instant getReceivedAt() { return receivedAt; }
    public void setReceivedAt(Instant receivedAt) { this.receivedAt = receivedAt; }
    public Instant getProcessedAt() { return processedAt; }
    public void setProcessedAt(Instant processedAt) { this.processedAt = processedAt; }
}
