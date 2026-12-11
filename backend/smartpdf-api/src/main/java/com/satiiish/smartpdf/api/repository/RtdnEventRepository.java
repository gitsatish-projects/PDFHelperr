package com.satiiish.smartpdf.api.repository;

import com.satiiish.smartpdf.api.domain.RtdnEventEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface RtdnEventRepository extends JpaRepository<RtdnEventEntity, Long> {
    Optional<RtdnEventEntity> findByPubsubMessageId(String pubsubMessageId);
}
