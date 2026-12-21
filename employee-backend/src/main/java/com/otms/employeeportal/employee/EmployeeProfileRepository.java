package com.otms.employeeportal.employee;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface EmployeeProfileRepository extends JpaRepository<EmployeeProfile, Long> {
    Optional<EmployeeProfile> findByAccountId(Long accountId);
    List<EmployeeProfile> findByPersonalEmailIgnoreCase(String personalEmail);
}
