package com.satiiish.smartpdf.api.repository;

import com.satiiish.smartpdf.api.domain.AppConfigEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface AppConfigRepository extends JpaRepository<AppConfigEntity, Long> {
    Optional<AppConfigEntity> findByPackageName(String packageName);
}
