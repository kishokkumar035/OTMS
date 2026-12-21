package com.otms.employeeportal.shift;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface CompanyShiftConfigRepository extends JpaRepository<CompanyShiftConfig, Long> {
    Optional<CompanyShiftConfig> findByTenantId(String tenantId);
}
