package com.otms.employeeportal.settings;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface CompanySecuritySettingsRepository extends JpaRepository<CompanySecuritySettings, Long> {
    Optional<CompanySecuritySettings> findByTenantId(String tenantId);
}
