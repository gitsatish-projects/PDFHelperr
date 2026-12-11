package com.satiiish.smartpdf.api.service;

import com.satiiish.smartpdf.api.config.AppProperties;
import com.satiiish.smartpdf.api.domain.AppConfigEntity;
import com.satiiish.smartpdf.api.dto.AppConfigResponse;
import com.satiiish.smartpdf.api.repository.AppConfigRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
public class ConfigService {

    private final AppConfigRepository repository;
    private final AppProperties properties;

    public ConfigService(AppConfigRepository repository, AppProperties properties) {
        this.repository = repository;
        this.properties = properties;
    }

    @Transactional(readOnly = true)
    public AppConfigResponse getConfig(String packageName) {
        String targetPackage = (packageName != null && !packageName.isBlank())
                ? packageName
                : properties.packageName();

        return repository.findByPackageName(targetPackage)
                .map(this::toResponse)
                .orElseGet(() -> new AppConfigResponse(
                        properties.packageName(),
                        1,
                        1,
                        properties.subscriptionProductId(),
                        properties.subscriptionBasePlanId(),
                        true,
                        180,
                        properties.privacyPolicyUrl(),
                        properties.supportUrl(),
                        properties.supportEmail(),
                        Instant.now().toEpochMilli()
                ));
    }

    private AppConfigResponse toResponse(AppConfigEntity entity) {
        return new AppConfigResponse(
                entity.getPackageName(),
                entity.getMinSupportedVersionCode(),
                entity.getLatestVersionCode(),
                entity.getSubscriptionProductId(),
                entity.getSubscriptionBasePlanId(),
                entity.isAdsEnabled(),
                entity.getInterstitialCooldownSeconds(),
                entity.getPrivacyPolicyUrl(),
                entity.getSupportUrl(),
                entity.getSupportEmail(),
                Instant.now().toEpochMilli()
        );
    }
}
