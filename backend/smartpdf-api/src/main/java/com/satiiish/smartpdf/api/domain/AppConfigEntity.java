package com.satiiish.smartpdf.api.domain;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "app_config")
public class AppConfigEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "package_name", nullable = false, unique = true)
    private String packageName;

    @Column(name = "min_supported_version_code", nullable = false)
    private int minSupportedVersionCode;

    @Column(name = "latest_version_code", nullable = false)
    private int latestVersionCode;

    @Column(name = "subscription_product_id", nullable = false)
    private String subscriptionProductId;

    @Column(name = "subscription_base_plan_id", nullable = false)
    private String subscriptionBasePlanId;

    @Column(name = "ads_enabled", nullable = false)
    private boolean adsEnabled;

    @Column(name = "interstitial_cooldown_seconds", nullable = false)
    private int interstitialCooldownSeconds;

    @Column(name = "privacy_policy_url", nullable = false)
    private String privacyPolicyUrl;

    @Column(name = "support_url", nullable = false)
    private String supportUrl;

    @Column(name = "support_email", nullable = false)
    private String supportEmail;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public Long getId() { return id; }
    public String getPackageName() { return packageName; }
    public int getMinSupportedVersionCode() { return minSupportedVersionCode; }
    public int getLatestVersionCode() { return latestVersionCode; }
    public String getSubscriptionProductId() { return subscriptionProductId; }
    public String getSubscriptionBasePlanId() { return subscriptionBasePlanId; }
    public boolean isAdsEnabled() { return adsEnabled; }
    public int getInterstitialCooldownSeconds() { return interstitialCooldownSeconds; }
    public String getPrivacyPolicyUrl() { return privacyPolicyUrl; }
    public String getSupportUrl() { return supportUrl; }
    public String getSupportEmail() { return supportEmail; }
    public Instant getUpdatedAt() { return updatedAt; }
}
