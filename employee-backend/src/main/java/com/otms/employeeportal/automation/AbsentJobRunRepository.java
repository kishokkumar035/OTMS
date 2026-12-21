package com.otms.employeeportal.automation;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;

public interface AbsentJobRunRepository extends JpaRepository<AbsentJobRun, Long> {

    boolean existsByTenantIdAndRunDate(String tenantId, LocalDate runDate);
}
