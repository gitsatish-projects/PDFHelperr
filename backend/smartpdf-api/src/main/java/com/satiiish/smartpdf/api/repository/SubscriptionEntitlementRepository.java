package com.satiiish.smartpdf.api.repository;

import com.satiiish.smartpdf.api.domain.SubscriptionEntitlementEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SubscriptionEntitlementRepository extends JpaRepository<SubscriptionEntitlementEntity, Long> {
    Optional<SubscriptionEntitlementEntity> findByPurchaseToken(String purchaseToken);
    List<SubscriptionEntitlementEntity> findByInstallationIdOrderByUpdatedAtDesc(String installationId);
}
