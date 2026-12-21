package com.otms.employeeportal.employee;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface EmployeePreferenceRepository extends JpaRepository<EmployeePreference, Long> {
    Optional<EmployeePreference> findByAccountId(Long accountId);
}
