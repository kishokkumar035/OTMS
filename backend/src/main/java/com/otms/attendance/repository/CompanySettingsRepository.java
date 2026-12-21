package com.otms.attendance.repository;

import com.otms.attendance.model.CompanySettings;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

public interface CompanySettingsRepository extends MongoRepository<CompanySettings, String> {
    Optional<CompanySettings> findByTenantId(String tenantId);
    void deleteByTenantId(String tenantId);
}
