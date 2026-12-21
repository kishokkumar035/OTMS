package com.otms.employeeportal.shift;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface EmployeeShiftAssignmentRepository extends JpaRepository<EmployeeShiftAssignment, Long> {
    List<EmployeeShiftAssignment> findByTenantId(String tenantId);
    Optional<EmployeeShiftAssignment> findByAccountId(Long accountId);
    Optional<EmployeeShiftAssignment> findByTenantIdAndEmployeeCodeIgnoreCase(String tenantId, String employeeCode);
    List<EmployeeShiftAssignment> findByTenantIdAndShiftId(String tenantId, Long shiftId);
}
