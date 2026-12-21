package com.otms.employeeportal.settings;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface CompanyNotificationSettingsRepository extends JpaRepository<CompanyNotificationSettings, Long> {
    Optional<CompanyNotificationSettings> findByTenantId(String tenantId);
}
