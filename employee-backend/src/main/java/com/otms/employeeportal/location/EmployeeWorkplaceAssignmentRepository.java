package com.otms.employeeportal.location;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface EmployeeWorkplaceAssignmentRepository extends JpaRepository<EmployeeWorkplaceAssignment, Long> {
    Optional<EmployeeWorkplaceAssignment> findByTenantIdAndSubjectTypeAndSubjectIdIgnoreCase(
            String tenantId, String subjectType, String subjectId);
    List<EmployeeWorkplaceAssignment> findByTenantIdAndSubjectType(String tenantId, String subjectType);
    List<EmployeeWorkplaceAssignment> findByLocationId(Long locationId);
}
