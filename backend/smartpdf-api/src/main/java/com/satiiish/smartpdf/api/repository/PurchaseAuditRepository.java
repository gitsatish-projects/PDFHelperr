package com.satiiish.smartpdf.api.repository;

import com.satiiish.smartpdf.api.domain.PurchaseAuditEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PurchaseAuditRepository extends JpaRepository<PurchaseAuditEntity, Long> {
}
